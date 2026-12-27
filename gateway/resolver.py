"""快析服务端。只在回环地址接受请求，外层部署需 TLS 和访问控制。"""
import asyncio
import io
import json
import os
import re
import secrets
import time
from collections import OrderedDict, deque
from dataclasses import dataclass
from urllib.parse import urlsplit

from aiohttp import ClientError, ClientSession, ClientTimeout, web
from PIL import Image
from playwright.async_api import async_playwright, Error as BrowserError

WEB = 'http://127.0.0.1:8777/'
API = 'http://127.0.0.1:9000/'
LEGACY = 'https://api-new.ifphp.com/api/'
SKY = re.compile(r'https://bsky\.app/profile/[a-zA-Z0-9.:-]+/post/[a-z0-9]{13}/?')
LIMIT = 8 * 1024 * 1024


class Failure(Exception):
    def __init__(self, status=502, retry=False, delay=0):
        self.status, self.retry, self.delay = status, retry, delay


def check_status(status, headers):
    if status == 429:
        normalized = {k.lower():v for k,v in headers.items()}
        seconds = normalized.get('retry-after', normalized.get('ratelimit-reset', '60'))
        raise Failure(429, False, int(seconds) if seconds.isdigit() else 60)
    if status != 200:
        raise Failure(status if 400 <= status < 600 else 502, status in (500,502,503,504))


def valid_link(value):
    if not isinstance(value, str) or len(value) > 4096 or re.search(r'[\s\\\x00-\x1f]', value):
        return False
    try:
        u = urlsplit(value)
        return (u.scheme == 'https' and bool(u.hostname) and not u.username and not u.password
                and u.port in (None,443) and '.' in u.hostname and
                re.fullmatch(r'[a-z0-9.-]+\.[a-z]{2,}', u.hostname) is not None)
    except ValueError:
        return False


def legacy_result(body):
    if not isinstance(body, dict):
        raise Failure(502, True)
    try:
        code = int(body.get('code', 0))
    except (TypeError, ValueError):
        raise Failure()
    if code != 200:
        check_status(code, {})
    data = body.get('data')
    if not isinstance(data, dict):
        raise Failure(502, True)
    # Preserve the original response shape, including gallery objects and bitrate labels.
    candidates = [data.get('url')]
    music = data.get('music')
    if isinstance(music, dict):
        candidates.append(music.get('url'))
    for key in ['images','image_list','urls','img_list','pics','photos','live_photo','video_backup','audio_backup']:
        rows = data.get(key)
        if isinstance(rows, list):
            for item in rows:
                if isinstance(item, dict):
                    candidates.extend(item.get(k) for k in ('image','url','video'))
                else:
                    candidates.append(item)
    if not any(valid_link(v.replace('http://','https://',1)) for v in candidates if isinstance(v,str)):
        raise Failure(502, True)
    return {'code':200, 'platform':body.get('platform'), 'data':data}


@dataclass
class Stat:
    calls: int = 0
    ok: int = 0
    failures: int = 0
    until: float = 0
    probing: bool = False
    last_ms: int = 0

    def view(self):
        return dict(calls=self.calls, success=self.ok,
                    ratio=round(self.ok/self.calls,4) if self.calls else None,
                    cooldown=max(0,round(self.until-time.monotonic())), last_ms=self.last_ms)


class Router:
    def __init__(self, adapters, timeout=46):
        self.adapters, self.timeout = adapters, timeout
        self.stats = {k: Stat() for k in adapters}

    async def parse(self, link, engine):
        if not valid_link(link) or engine not in ('svparse','dyjx'):
            raise Failure(400)
        order = ['dyjx'] if engine == 'dyjx' else ['svparse']
        if engine == 'svparse' and SKY.fullmatch(link.split('?')[0].split('#')[0]):
            order.insert(0, 'cobalt')
        deadline = time.monotonic()+58
        last = Failure(503)
        for name in order:
            if name not in self.adapters:
                continue
            stat = self.stats[name]
            start = time.monotonic()
            if stat.until > start or stat.probing:
                if stat.until > start and stat.failures == 0:
                    raise Failure(429, delay=max(1,int(stat.until-start)))
                continue
            if start >= deadline:
                raise Failure(504)
            stat.probing = bool(stat.until)
            stat.calls += 1
            try:
                async with asyncio.timeout(min(self.timeout,deadline-start)):
                    result = await self.adapters[name](link)
                stat.ok += 1
                stat.failures = stat.until = 0
                return dict(result, channel=name)
            except TimeoutError:
                last = Failure(504,True)
            except Failure as e:
                last = e
            except (OSError, ValueError, BrowserError, ClientError):
                last = Failure(502,True)
            finally:
                stat.probing = False
                stat.last_ms = round((time.monotonic()-start)*1000)
            if last.status == 429:
                stat.failures = 0
                stat.until = time.monotonic()+max(1,last.delay)
            elif last.status == 501:
                stat.until = stat.failures = 0
            elif last.retry:
                stat.failures += 1
                if stat.failures >= 3:
                    stat.until = time.monotonic()+60
            else:
                stat.until = stat.failures = 0
            if not last.retry:
                raise last
        raise last




async def bounded(response, limit):
    result = bytearray()
    async for chunk in response.content.iter_chunked(65536):
        result.extend(chunk)
        if len(result) > limit:
            raise Failure(502)
    return bytes(result)


def verify_image(raw):
    with Image.open(io.BytesIO(raw), formats=['WEBP','PNG','JPEG']) as im:
        if im.width * im.height > 25000000:
            raise Failure()
        im.load()
        return Image.MIME[im.format]


class Service:
    def __init__(self, origin, key='', cobalt=False, video=False):
        if not valid_link(origin) or urlsplit(origin).path not in ('','/') or '?' in origin or '#' in origin:
            raise ValueError('PUBLIC_ORIGIN must be a bare HTTPS origin')
        self.origin = origin.rstrip('/')
        self.key = key
        self.video_enabled = video
        self.cobalt_enabled = cobalt
        self.media = OrderedDict()
        self.slots = asyncio.Semaphore(2)
        self.window = deque()
        self.ready = {}
        self.browser = None
        routes = {}
        if key:
            for name in ['svparse','dyjx']:
                routes[name] = lambda link, n=name: self.legacy(link,n)
        if cobalt:
            routes['cobalt'] = self.cobalt
        self.router = Router(routes)

    async def lifecycle(self, app):
        self.http = ClientSession(timeout=ClientTimeout(total=14),trust_env=True)
        self.local = ClientSession(timeout=ClientTimeout(total=12))
        if self.cobalt_enabled:
            self.pw = await async_playwright().start()
        try:
            await self.probe()
            task = asyncio.create_task(self.monitor())
            try:
                yield
            finally:
                task.cancel()
                await asyncio.gather(task,return_exceptions=True)
        finally:
            if self.browser:
                await self.browser.close()
            if self.cobalt_enabled:
                await self.pw.stop()
            await self.local.close()
            await self.http.close()

    async def monitor(self):
        while True:
            await asyncio.sleep(60)
            self.expire()
            await self.probe()

    async def probe(self):
        async def one(name,url):
            client = self.local if name == 'cobalt' else self.http
            try:
                async with asyncio.timeout(5):
                    async with client.get(url,allow_redirects=False) as r:
                        self.ready[name] = r.status == 200
                        if name == 'cobalt':
                            meta = await r.json()
                            self.ready[name] = r.status == 200 and meta['cobalt']['services'] == ['bluesky'] and meta['cobalt']['version'] == '11.7.1'
                    if name == 'cobalt':
                        async with client.get(WEB,allow_redirects=False) as r:
                            self.ready[name] &= r.status == 200
            except (ClientError, TimeoutError, OSError, ValueError, KeyError, TypeError):
                self.ready[name] = False
        checks = []
        if self.cobalt_enabled:
            checks.append(one('cobalt',API))
        if self.key:
            checks.append(one('legacy','https://api-new.ifphp.com/system-api/market/apis/5'))
        await asyncio.gather(*checks)

    async def legacy(self, link, name):
        async with self.http.get(LEGACY+name,params={'url':link},allow_redirects=False,
                                 headers={'X-API-Key':self.key,'Accept':'application/json'}) as r:
            check_status(r.status,r.headers)
            raw = await bounded(r,2*1024*1024)
            if self.key.encode() in raw or b'captcha' in raw.lower() or b'cf-chl-' in raw:
                raise Failure(403)
            return legacy_result(json.loads(raw))

    async def submit(self,link):
        # Only the locally built, unmodified Cobalt Web is controlled here.
        if not self.browser or not self.browser.is_connected():
            async with self.launch_lock:
                if not self.browser or not self.browser.is_connected():
                    self.browser = await self.pw.chromium.launch(
                        executable_path=os.getenv('CHROMIUM_PATH') or None,
                        env={'PATH':os.environ['PATH'],'HOME':os.environ.get('HOME','/tmp')})
        context = await self.browser.new_context(accept_downloads=False,service_workers='block')
        try:
            async def restrict(route):
                target = route.request.url
                if target.startswith(WEB) or target in (API,API+'session'):
                    await route.continue_()
                else:
                    await route.abort()
            await context.route('**/*',restrict)
            page = await context.new_page()
            page.set_default_timeout(16000)
            landing = await page.goto(WEB,wait_until='networkidle')
            if not landing or landing.status != 200:
                raise Failure(503, True)
            if await page.locator('iframe, .cf-turnstile').count():
                raise Failure(403)
            await page.locator('#link-area').fill(link)
            async with page.expect_response(lambda r: r.url==API and r.request.method=='POST') as reply:
                await page.locator('#download-button').click()
            r = await reply.value
            check_status(r.status,await r.all_headers())
            if 'application/json' not in (await r.header_value('content-type') or ''):
                raise Failure(403)
            payload = await r.json()
            if not isinstance(payload, dict) or payload.get('status')=='error':
                raise Failure(422)
            return payload
        finally:
            await context.close()

    def expire(self):
        now = time.monotonic()
        while self.media and next(iter(self.media.values()))[0] < now:
            self.media.popitem(last=False)

    async def image(self,url):
        if not isinstance(url,str):
            raise Failure()
        if url.startswith(API+'tunnel?'):
            client = self.local
        elif url.startswith('https://cdn.bsky.app/img/'):
            client = self.http
        else:
            raise Failure()
        async with client.get(url,allow_redirects=False) as r:
            check_status(r.status,r.headers)
            raw = await bounded(r,LIMIT)
        mime = await asyncio.to_thread(verify_image,raw)
        return mime,raw

    def cache(self, mime, raw):
        self.expire()
        token = secrets.token_urlsafe(24)
        self.media[token] = (time.monotonic()+900,mime,raw)
        while sum(len(m[2]) for m in self.media.values())>96*1024*1024:
            self.media.popitem(last=False)
        return self.origin+'/media/'+token

    async def clip(self, url):
        if not isinstance(url,str) or not url.startswith(API+'tunnel?'):
            raise Failure()
        async with self.local.get(url,allow_redirects=False,timeout=ClientTimeout(total=33)) as r:
            check_status(r.status,r.headers)
            raw = await bounded(r,48*1024*1024)
        if raw[4:8] != b'ftyp':
            raise Failure(502, True)
        proc = await asyncio.create_subprocess_exec('ffprobe','-v','error','-protocol_whitelist','pipe',
            '-f','mov','-select_streams','v:0','-count_packets','-show_entries',
            'stream=width,height,nb_read_packets,duration','-of','json','pipe:0',
            stdin=asyncio.subprocess.PIPE,stdout=asyncio.subprocess.PIPE,stderr=asyncio.subprocess.DEVNULL)
        try:
            out,_ = await asyncio.wait_for(proc.communicate(raw),4)
        finally:
            if proc.returncode is None:
                proc.kill()
                await proc.wait()
        streams=json.loads(out).get('streams',[])
        if proc.returncode or not streams or int(streams[0].get('nb_read_packets',0))<=0:
            raise Failure(502, True)
        track=streams[0]
        info={'type':'video','width':track.get('width'),'height':track.get('height'),'size':len(raw)}
        if track.get('duration') not in (None,'N/A'):
            info['duration']=float(track['duration'])
        info['url']=self.cache('video/mp4',raw)
        return info

    async def cobalt(self, link):
        if not self.ready.get('cobalt') or self.slots.locked():
            raise Failure(503,True)
        async with self.slots:
            url = link.split('?')[0].split('#')[0]
            body = await self.submit(url)
            author = {'name':url.split('/')[4]}
            if body.get('status')=='tunnel' and str(body.get('filename')).lower().endswith('.mp4'):
                if not self.video_enabled:
                    raise Failure(501, True)
                info = await self.clip(body.get('url'))
                info['author'] = author
                return {'code':200,'platform':'bluesky','data':info}
            if body.get('status') == 'picker':
                rows = body.get('picker')
                if not isinstance(rows,list) or not 1<=len(rows)<=4 or not all(
                    isinstance(row,dict) and row.get('type')=='photo' for row in rows):
                    raise Failure(422)
                urls = [row.get('url') for row in rows]
            elif body.get('status') in ['tunnel','redirect'] and str(body.get('filename')).lower().endswith(('.jpg','.jpeg','.png','.webp')):
                urls = [body.get('url')]
            else:
                # Never advertise an unverified video, empty stream or mux job.
                raise Failure(502,True)
            images = await asyncio.gather(*(self.image(u) for u in urls))
            links = [self.cache(mime,raw) for mime,raw in images]
            return {'code':200,'platform':'bluesky','data':{'type':'image','images':links,
                    'cover':links[0],'author':{'name':url.split('/')[4]}}}

    async def resolve(self,request):
        now = time.monotonic()
        while self.window and now-self.window[0]>=60:
            self.window.popleft()
        if len(self.window)>=18:
            raise web.HTTPTooManyRequests(headers={'Retry-After':'60'})
        self.window.append(now)
        if request.content_type != 'application/json':
            raise web.HTTPUnsupportedMediaType()
        try:
            body = await request.json()
            if not isinstance(body,dict):
                raise Failure(400)
            result = await self.router.parse(body.get('url'),request.match_info['name'])
            return web.json_response(result,headers={'Cache-Control':'no-store'})
        except (ValueError,UnicodeError):
            raise web.HTTPBadRequest()
        except Failure as e:
            headers = {'Retry-After':str(e.delay)} if e.delay else {}
            return web.json_response({'code':e.status,'msg':'解析未完成或服务不可用'},status=e.status,headers=headers)

    async def file(self,request):
        self.expire()
        record = self.media.get(request.match_info['token'])
        if not record:
            raise web.HTTPNotFound()
        raw = record[2]
        headers = {'Cache-Control':'private, no-store','X-Content-Type-Options':'nosniff','Accept-Ranges':'bytes'}
        status = 200
        if 'Range' in request.headers:
            try:
                start,end,_ = request.http_range.indices(len(raw))
                if end <= start:
                    raise ValueError()
            except ValueError:
                raise web.HTTPRequestRangeNotSatisfiable(headers={'Content-Range':f'bytes */{len(raw)}'})
            headers['Content-Range'] = f'bytes {start}-{end-1}/{len(raw)}'
            raw = raw[start:end]
            status = 206
        return web.Response(body=raw,status=status,content_type=record[1],headers=headers)

    async def health(self,request):
        states = {k:v.view() for k,v in self.router.stats.items()}
        ok = any(self.ready.get(k if k=='cobalt' else 'legacy') and not states[k]['cooldown'] for k in states)
        return web.json_response(dict(ready=self.ready,stats=states,cobalt_video=self.video_enabled and self.cobalt_enabled),status=200 if ok else 503)

    def app(self):
        self.launch_lock = asyncio.Lock()
        obj = web.Application(client_max_size=8192)
        obj.cleanup_ctx.append(self.lifecycle)
        obj.router.add_post('/api/{name:svparse|dyjx}',self.resolve)
        obj.router.add_get('/media/{token}',self.file)
        obj.router.add_get('/health',self.health)
        return obj


if __name__=='__main__':
    service = Service(os.environ['PUBLIC_ORIGIN'],os.getenv('VIDEOPARSE_API_KEY',''),
                      os.getenv('ENABLE_COBALT')=='1',os.getenv('ENABLE_COBALT_VIDEO')=='1')
    web.run_app(service.app(),host='127.0.0.1',port=8778,access_log=None)

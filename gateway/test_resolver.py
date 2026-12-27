import asyncio
import time
import unittest
from unittest.mock import AsyncMock

from aiohttp.test_utils import TestClient, TestServer
from resolver import Router, Service, Failure, check_status, legacy_result

POST='https://bsky.app/profile/kenney.nl/post/3miy76ersoc25'
OTHER='https://www.douyin.com/video/1234'
VIDEO={'code':200,'data':{'url':'https://example.org/main.mp4','cover':'https://example.org/cover.jpg',
        'author':{'name':'Fixture'},'video_backup':[{'label':'HD','url':'https://example.org/hd.mp4'}]}}


class Routing(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        self.a=AsyncMock(return_value={'code':200})
        self.b=AsyncMock(return_value=VIDEO)
        self.router=Router({'cobalt':self.a,'svparse':self.b,'dyjx':self.b},timeout=.05)

    async def test_only_supported(self):
        for url in (OTHER,POST.replace('bsky.app','bsky.app.example.org')):
            self.assertEqual((await self.router.parse(url,'svparse'))['channel'],'svparse')
        self.a.assert_not_called()

    async def test_original(self):
        self.assertEqual((await self.router.parse(POST,'dyjx'))['channel'],'dyjx')
        self.a.assert_not_called()

    async def test_fallback(self):
        self.a.side_effect=Failure(503,True)
        self.assertEqual((await self.router.parse(POST,'svparse'))['channel'],'svparse')
        self.assertEqual(self.router.stats['cobalt'].view()['ratio'],0)
        self.assertEqual(self.router.stats['svparse'].view()['ratio'],1)

    async def test_timeout(self):
        async def hang(_): await asyncio.sleep(1)
        self.a.side_effect=hang
        self.assertEqual((await self.router.parse(POST,'svparse'))['channel'],'svparse')

    async def test_breaker(self):
        self.a.side_effect=TimeoutError
        for _ in range(4): await self.router.parse(POST,'svparse')
        self.assertEqual(self.a.call_count,3)
        self.router.stats['cobalt'].until=time.monotonic()-1
        self.a.side_effect=None
        self.assertEqual((await self.router.parse(POST,'svparse'))['channel'],'cobalt')
        self.assertEqual(self.router.stats['cobalt'].view()['ratio'],.25)

    async def test_protected(self):
        for code in (401,402,403,422,429):
            self.a.side_effect=Failure(code,False,45)
            with self.assertRaises(Failure) as err: await self.router.parse(POST,'svparse')
            self.assertEqual(err.exception.status,code)
        with self.assertRaises(Failure): await self.router.parse(POST,'svparse')
        self.b.assert_not_called()
        self.assertEqual(self.a.call_count,5)

    async def test_rate_headers(self):
        with self.assertRaises(Failure) as err: check_status(429,{'Retry-After':'34'})
        self.assertEqual(err.exception.delay,34)

    async def test_reject_unsafe(self):
        for link in ['file:///x','http://example.org','https://127.0.0.1/','https://secret@host.test/',None]:
            with self.assertRaises(Failure): await self.router.parse(link,'svparse')
        self.b.assert_not_called()

    def test_fields(self):
        self.assertEqual(legacy_result(VIDEO)['data'],VIDEO['data'])
        data={'live_photo':[{'image':'https://example.org/post.jpg','video':'https://example.org/post.mov'}]}
        self.assertEqual(legacy_result({'code':'200','data':data})['data'],data)

    def test_no_fake_success(self):
        for data in [{},{'cover':'https://example.org/x'},{'urls':[]}]:
            with self.assertRaises(Failure): legacy_result({'code':200,'data':data})

    async def test_video_quarantine(self):
        svc=Service('https://test.invalid',cobalt=True)
        svc.ready['cobalt']=True
        svc.submit=AsyncMock(return_value={'status':'tunnel','filename':'sample.mp4','url':'http://127.0.0.1:9000/tunnel?id=x'})
        svc.clip=AsyncMock()
        for _ in range(3):
            with self.assertRaises(Failure) as err: await svc.router.parse(POST,'svparse')
            self.assertEqual(err.exception.status,501)
        self.assertEqual(svc.router.stats['cobalt'].until,0)
        svc.clip.assert_not_called()

    async def test_media(self):
        svc=Service('https://test.invalid')
        async with TestClient(TestServer(svc.app())) as c:
            url=svc.cache('video/mp4',b'0123456789').removeprefix(svc.origin)
            r=await c.get(url,headers={'Range':'bytes=3-6'})
            self.assertEqual(r.status,206)
            self.assertEqual(await r.read(),b'3456')
            self.assertEqual((await c.get(url,headers={'Range':'bytes=90-99'})).status,416)
            key=url.split('/')[-1]
            svc.media[key]=(time.monotonic()-1,'video/mp4',b'')
            self.assertEqual((await c.get(url)).status,404)

    async def test_offline(self):
        svc=Service('https://test.invalid')
        async with TestClient(TestServer(svc.app())) as c:
            self.assertEqual((await c.get('/health')).status,503)
            self.assertEqual((await c.post('/api/svparse',json={'url':POST})).status,503)
            self.assertEqual((await c.get('/api/svparse')).status,405)
            self.assertEqual((await c.get('/media/unknown')).status,404)

    async def test_quota(self):
        svc=Service('https://test.invalid')
        async with TestClient(TestServer(svc.app())) as c:
            svc.window.extend([time.monotonic()]*18)
            self.assertEqual((await c.post('/api/svparse',json={'url':POST})).status,429)

if __name__=='__main__': unittest.main()

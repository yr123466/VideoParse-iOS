"""Run only against a local, Bluesky-only, noncommercial Cobalt test instance."""
import asyncio
from aiohttp.test_utils import TestClient, TestServer
from resolver import Service,verify_image

async def run():
    service=Service('https://test.invalid',cobalt=True,video=True)
    async with TestClient(TestServer(service.app())) as test:
        for post,count in [('3miy76ersoc25',1),('3mrrjlvasoc2x',2),('3n4pxpc54fc2w',1),('3lrfkfnywrc24',0)]:
            url='https://bsky.app/profile/kenney.nl/post/'+post
            r=await test.post('/api/svparse',json={'url':url})
            d=await r.json()
            print(post,r.status,d.get('channel'),flush=True)
            if count==0:
                assert r.status==200 and d['data']['type']=='video'
                path=d['data']['url'].removeprefix(service.origin)
                file=await test.get(path)
                video=await file.read()
                assert video[4:8]==b'ftyp' and len(video)==d['data']['size']
                part=await test.get(path,headers={'Range':'bytes=1024-2047'})
                assert part.status==206 and await part.read()==video[1024:2048]
                print('mp4',len(video),d['data']['width'],d['data']['height'],part.status,flush=True)
                continue
            assert r.status==200 and len(d['data']['images'])==count
            for image in d['data']['images']:
                file=await test.get(image.removeprefix(service.origin))
                raw=await file.read()
                print(file.status,verify_image(raw),len(raw),flush=True)
                assert file.status==200 and verify_image(raw)==file.content_type
        print(await (await test.get('/health')).json())
asyncio.run(run())

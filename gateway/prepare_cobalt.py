"""Apply only to a clean checkout of Cobalt 11.7.1. See NOTICE.md."""
from pathlib import Path
import sys, json
root = Path(sys.argv[1]) / 'api'
if json.loads((root/'package.json').read_text())['version'] != '11.7.1':
    raise SystemExit('Unexpected Cobalt version')
def patch(name, changes):
    p=root/'src'/name
    text=p.read_text()
    for old,new in changes:
        if text.count(old)!=1:
            raise SystemExit(f'Unexpected source: {name}')
        text=text.replace(old,new)
    p.write_text('// Modified for QuickParse on 2026-12-27. See gateway/NOTICE.md.\n'+text)
patch('stream/manage.js',[("let streamLink = new URL('/itunnel',",r"""const suffix = new URL(url).pathname.match(/\.(ts|m3u8|m4s|mp4)$/i)?.[0] ?? '';
    let streamLink = new URL('/itunnel' + suffix,""")])
patch('core/itunnel.js',[("get('/itunnel', streamTunnel)","get(['/itunnel','/itunnel.ts','/itunnel.m3u8','/itunnel.m4s','/itunnel.mp4'], streamTunnel)")])
patch('stream/ffmpeg.js',[
    ('await estimateTunnelLength(streamInfo, estimateMultiplier)','streamInfo.isHLS ? -1 : await estimateTunnelLength(streamInfo, estimateMultiplier)'),
    ("'-map', '0:a:0'","'-map', '0:a:0?'"),
    ("urls.flatMap(url => ['-i', url])","urls.flatMap(url => streamInfo.isHLS ? ['-f', 'hls', '-i', url] : ['-i', url])")])

import os, json, hashlib, subprocess, urllib.request, urllib.parse, pathlib
ROOT=pathlib.Path(r'C:/Users/57064/app/aerial-tv'); DIST=ROOT/'dist'; REPO='abai569/orchard-manager-updates'; TAG='1.5.0/182'
TOKEN=os.environ['DSH_SECRET_GITTEE_TOKEN']
assets=[DIST/f'orange-desktop-1.5.0-{x}.apk' for x in 'sgl']+[DIST/'SHA256SUMS-desktop-1.5.0.txt',DIST/'CHANGELOG-desktop-1.5.0.md']
notes=(DIST/'CHANGELOG-desktop-1.5.0.md').read_text(encoding='utf-8')
def gh(*a): return subprocess.check_output(['gh',*a], text=True, encoding='utf-8')
def api(path,data=None,method=None):
    u='https://gitee.com/api/v5/repos/'+REPO+path
    if data is None: u += ('&' if '?' in u else '?') + urllib.parse.urlencode({'access_token':TOKEN})
    else: data=urllib.parse.urlencode(dict(data,access_token=TOKEN)).encode()
    req=urllib.request.Request(u,data=data,method=method)
    with urllib.request.urlopen(req,timeout=180) as r: return json.load(r)
def main():
    releases=json.loads(gh('api',f'repos/{REPO}/releases?per_page=100'))
    if not any(r['tag_name']==TAG for r in releases):
        gh('release','create',TAG,'--repo',REPO,'--title','橙龙桌面 1.5.0','--notes-file',str(assets[-1]),'--latest=false')
    gh('release','upload',TAG,*map(str,assets),'--repo',REPO,'--clobber')
    releases=api('/releases')
    release=next((r for r in releases if r['tag_name']==TAG),None)
    if release is None: release=api('/releases',{'tag_name':TAG,'name':'橙龙桌面 1.5.0','body':notes,'target_commitish':'master','prerelease':'false'})
    rid=release['id']; print('GITEE_RELEASE',rid,flush=True)
    for p in assets:
        boundary='----desktop150upload'; parts=[]
        parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="access_token"\r\n\r\n{TOKEN}\r\n'.encode())
        parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{p.name}"\r\nContent-Type: application/octet-stream\r\n\r\n'.encode()+p.read_bytes()+b'\r\n')
        parts.append(f'--{boundary}--\r\n'.encode())
        req=urllib.request.Request(f'https://gitee.com/api/v5/repos/{REPO}/releases/{rid}/attach_files',data=b''.join(parts),headers={'Content-Type':'multipart/form-data; boundary='+boundary})
        with urllib.request.urlopen(req,timeout=300) as r: print('GITEE_ASSET',p.name,json.load(r).get('browser_download_url'),flush=True)
    (DIST/'desktop150-release-state.json').write_text(json.dumps({'tag':TAG,'gitee_id':rid},ensure_ascii=False),encoding='utf-8')
if __name__=='__main__': main()

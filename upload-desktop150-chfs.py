import hashlib, pathlib, paramiko, shlex
root=pathlib.Path('C:/Users/57064/app/aerial-tv/dist')
c=paramiko.SSHClient(); c.load_system_host_keys(); c.set_missing_host_key_policy(paramiko.AutoAddPolicy()); c.connect('10.0.0.1', username='root', password='password', timeout=30)
s=c.open_sftp()
for x in 'SGL':
 p=root/f'orange-desktop-1.5.0-{x.lower()}.apk'; tmp=f'/mnt/share/desktop150-{x}.apk'; dest=f'/mnt/share/橙龙桌面-1.5.0-{x}.apk'
 s.put(str(p),tmp)
 h=hashlib.sha256(p.read_bytes()).hexdigest()
 _,o,_=c.exec_command('sha256sum '+shlex.quote(tmp)); remote=o.read().decode().split()[0]
 if remote != h: raise RuntimeError((x,remote,h))
 _,o,_=c.exec_command('mv -f '+shlex.quote(tmp)+' '+shlex.quote(dest))
 if o.channel.recv_exit_status()!=0: raise RuntimeError(x)
 print(x,p.stat().st_size,h,flush=True)
s.close(); c.close()

#!/usr/bin/env python3
"""Minimal Android binary-XML manifest metadata extraction (read-only)."""
import struct,zipfile,json,sys

def u16(b,o):return struct.unpack_from('<H',b,o)[0]
def u32(b,o):return struct.unpack_from('<I',b,o)[0]
def len8(b,o):
    a=b[o];return (((a&0x7f)<<8)|b[o+1],o+2) if a&128 else (a,o+1)
def len16(b,o):
    a=u16(b,o);return (((a&0x7fff)<<16)|u16(b,o+2),o+4) if a&0x8000 else (a,o+2)
def strings(chunk):
    n=u32(chunk,8);flags=u32(chunk,16);start=u32(chunk,20);hdr=u16(chunk,2);utf8=bool(flags&256);result=[]
    for i in range(n):
        p=start+u32(chunk,hdr+4*i)
        if utf8:
            _,p=len8(chunk,p);l,p=len8(chunk,p);result.append(chunk[p:p+l].decode('utf8'))
        else:
            l,p=len16(chunk,p);result.append(chunk[p:p+l*2].decode('utf-16le'))
    return result

def read_manifest(data):
    total=u32(data,4);p=u16(data,2);ss=[];out=[]
    def get(idx):return ss[idx] if idx<len(ss) else None
    while p<total:
        typ=u16(data,p);hdr=u16(data,p+2);size=u32(data,p+4);c=data[p:p+size]
        if size<8 or p+size>total:raise ValueError('bad chunk')
        if typ==1:ss=strings(c)
        if typ==0x0102:
            name=get(u32(c,20));astart=u16(c,24);asz=u16(c,26);count=u16(c,28);attrs={}
            for i in range(count):
                off=16+astart+i*asz;ns=get(u32(c,off));key=get(u32(c,off+4));raw=get(u32(c,off+8));t=c[off+15];val=u32(c,off+16)
                if raw is None:
                    if t==3:raw=get(val)
                    elif t==18:raw=bool(val)
                    elif t==16:raw=val
                    else:raw=f'0x{val:x}'
                attrs[key]=raw
            out.append((name,attrs))
        p+=size
    return out
if __name__=='__main__':
    for path in sys.argv[1:]:
        with zipfile.ZipFile(path) as z:
            rows=read_manifest(z.read('AndroidManifest.xml'))
            print(json.dumps({'file':path,'manifest':next(a for n,a in rows if n=='manifest'),'sdk':next(a for n,a in rows if n=='uses-sdk'),'permissions':[a for n,a in rows if n=='uses-permission'],'components':[dict(kind=n,attrs=a) for n,a in rows if n in ('activity','service')]},ensure_ascii=False))

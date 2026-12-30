#!/usr/bin/env python3
"""Verify original historical source/APK pairs. Requires Python 3, cryptography, OpenSSL, and JDK keytool. Does not write to the source directory."""
from pathlib import Path, PurePosixPath
from zipfile import ZipFile
import struct, re, hashlib, base64, subprocess, tempfile, json, xml.etree.ElementTree as ET
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding, ec
import argparse
# Focused verification of these historical APKs, not a replacement for Android SDK apksigner.
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('directory',type=Path,help='Directory containing StackAssist version source ZIP and APK pairs')
orig=parser.parse_args().directory
versions=['1.0','2.0','3.0','3.1','3.2','3.3','3.4','3.5']
u32=lambda b,p=0:struct.unpack_from('<I',b,p)[0]
u64=lambda b,p=0:struct.unpack_from('<Q',b,p)[0]
sha=lambda b:hashlib.sha256(b).hexdigest()
class Reader:
    def __init__(self,b):self.b=b;self.i=0
    def num(self):v=u32(self.b,self.i);self.i+=4;return v
    def field(self):
        n=self.num();assert self.i+n<=len(self.b)
        v=self.b[self.i:self.i+n];self.i+=n;return v
    def more(self):return self.i<len(self.b)
    def done(self):assert self.i==len(self.b),(self.i,len(self.b))
def fields(b):
    r=Reader(b)
    while r.more():yield r.field()
def verify_apk_schemes(b):
    eo=b.rfind(b'PK\x05\x06'); assert eo>=0
    cd=u32(b,eo+16); assert b[cd-16:cd]==b'APK Sig Block 42'
    size=u64(b,cd-24);begin=cd-size-8
    assert u64(b,begin)==size
    p=begin+8; schemes={}; keys={}; 
    while p<cd-24:
        n=u64(b,p); assert n>=4 and p+8+n<=cd-24
        id=u32(b,p+8); val=b[p+12:p+8+n]; p+=8+n
        keys[id]=val
    assert p==cd-24
    eoc=bytearray(b[eo:]);struct.pack_into('<I',eoc,16,begin)
    sections=(b[:begin],b[cd:eo],eoc)
    def digest_for(name):
        parts=[hashlib.new(name,b'\xa5'+struct.pack('<I',len(c))+c).digest()
               for s in sections for i in range(0,len(s),1048576) for c in [s[i:i+1048576]]]
        return hashlib.new(name,b'\x5a'+struct.pack('<I',len(parts))+b''.join(parts)).digest()
    algo={
        0x101:('sha256',hashes.SHA256,padding.PSS(mgf=padding.MGF1(hashes.SHA256()),salt_length=32)),
        0x102:('sha512',hashes.SHA512,padding.PSS(mgf=padding.MGF1(hashes.SHA512()),salt_length=64)),
        0x103:('sha256',hashes.SHA256,padding.PKCS1v15()),
        0x104:('sha512',hashes.SHA512,padding.PKCS1v15()),
        0x201:('sha256',hashes.SHA256,None),
        0x202:('sha512',hashes.SHA512,None)}
    for id,scheme in [(0x7109871a,'v2'),(0xf05368c0,'v3')]:
        if id not in keys:continue
        r=Reader(keys[id]);signers=r.field();r.done();certs=[]
        for signer in fields(signers):
            rr=Reader(signer);signed=rr.field()
            if scheme=='v3':lo=rr.num();hi=rr.num()
            signatures=rr.field();pk=rr.field();rr.done()
            sd=Reader(signed);digests=sd.field();certlist=sd.field()
            if scheme=='v3':assert (sd.num(),sd.num())==(lo,hi)
            _=sd.field()
            if scheme=='v2' and sd.more(): assert sd.field()==b''
            sd.done()
            certdata=list(fields(certlist))[0]
            cert=x509.load_der_x509_certificate(certdata);key=cert.public_key()
            assert key.public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)==pk
            dm={}
            for d in fields(digests):
                dr=Reader(d);aid=dr.num();dm[aid]=dr.field();dr.done()
            verified=0
            for s in fields(signatures):
                sr=Reader(s);aid=sr.num();sig=sr.field();sr.done()
                assert aid in algo, hex(aid)
                name,h,pad=algo[aid];assert dm[aid]==digest_for(name)
                if pad is None:key.verify(sig,signed,ec.ECDSA(h()))
                else:key.verify(sig,signed,pad,h())
                verified+=1
            assert verified>0;certs.append(sha(certdata))
        assert len(certs)==1;schemes[scheme]=certs[0]
    return schemes
def verify_v1(path):
    with ZipFile(path) as z:
        man=z.read('META-INF/MANIFEST.MF')
        sf=z.read('META-INF/STACK.SF')
        rsa=z.read('META-INF/STACK.RSA')
        full=base64.b64encode(hashlib.sha256(man).digest()).decode()
        assert re.search(r'SHA-256-Digest-Manifest: ([^\s]+)',sf.decode()).group(1)==full
        names=[]
        for section in re.split(br'\r?\n\r?\n',man):
            line=section.decode().replace('\r','')
            m=re.search(r'^Name: (.+)$',line,re.M)
            if not m:continue
            name=m.group(1); names.append(name)
            d=re.search(r'^SHA-256-Digest: ([^\s]+)',line,re.M).group(1)
            assert d==base64.b64encode(hashlib.sha256(z.read(name)).digest()).decode(), name
        assert set(names)=={v for v in z.namelist() if not v.startswith('META-INF/')}
        with tempfile.TemporaryDirectory() as t:
            f=Path(t);(f/'sig.der').write_bytes(rsa);(f/'msg.sf').write_bytes(sf)
            subprocess.run(['openssl','cms','-verify','-binary','-inform','DER','-in',str(f/'sig.der'),'-content',str(f/'msg.sf'),'-noverify','-out','/dev/null'],check=True,capture_output=True)
        cert_report=subprocess.check_output(['keytool','-printcert','-jarfile',str(path)],text=True)
        fingerprint=re.search(r'SHA256: ([A-Fa-f0-9:]+)',cert_report).group(1).replace(':','').lower()
        forbidden=[v for v in z.namelist() if v.lower().endswith(('.jpg','.jpeg','.png','.webp','.gif','.p12','.jks','.keystore','.pass'))]
        assert not forbidden,forbidden
        return fingerprint
# APK's binary AndroidManifest.xml metadata, minimal AXML parser.
def apk_manifest(path):
    with ZipFile(path) as z:b=z.read('AndroidManifest.xml')
    assert struct.unpack_from('<H',b)[0]==3
    p=8;strings=[];meta={};permissions=[]
    while p<len(b):
        typ,head,size=struct.unpack_from('<HHI',b,p);assert size>=head>=8 and p+size<=len(b)
        if typ==1:
            count,_,flags,so,_=struct.unpack_from('<IIIII',b,p+8)
            utf8=bool(flags&256)
            for i in range(count):
                off=p+so+u32(b,p+head+4*i)
                if utf8:
                    for j in range(2):
                        n=b[off];off+=1
                        if n&128:n=((n&127)<<8)|b[off];off+=1
                    s=b[off:off+n].decode('utf8')
                else:
                    n=struct.unpack_from('<H',b,off)[0];off+=2
                    if n&32768:n=((n&32767)<<16)|struct.unpack_from('<H',b,off)[0];off+=2
                    s=b[off:off+n*2].decode('utf-16le')
                strings.append(s)
        elif typ==0x102:
            ns,name=struct.unpack_from('<II',b,p+16)
            ast,asz,ac=struct.unpack_from('<HHH',b,p+24)
            at=p+16+ast;attrs={}
            for j in range(ac):
                q=at+j*asz
                _,an,raw=struct.unpack_from('<III',b,q)
                dtype=b[q+15];value=u32(b,q+16)
                attrs[strings[an]]=strings[raw] if raw!=0xffffffff else (strings[value] if dtype==3 else value)
            tag=strings[name]
            if tag=='manifest':meta.update(attrs)
            if tag=='uses-permission':permissions.append(attrs.get('name'))
            if tag=='uses-sdk':meta.update(attrs)
        p+=size
    return meta,permissions
report=[]
for v in versions:
    zpath=orig/f'StackAssist-{v}-source.zip'
    apath=orig/f'StackAssist-{v}.apk'
    ash=sha(apath.read_bytes()); zsh=sha(zpath.read_bytes())
    with ZipFile(zpath) as z:
        assert z.read('StackAssist/SHA256SUMS.txt').decode('utf-8').split()[0]==ash
        man=ET.fromstring(z.read('StackAssist/app/src/main/AndroidManifest.xml'))
    c=verify_v1(apath);schemes=verify_apk_schemes(apath.read_bytes())
    assert schemes.get('v2')==c and schemes.get('v3')==c
    meta,perms=apk_manifest(apath)
    a='{http://schemas.android.com/apk/res/android}'
    assert meta['package']==man.attrib['package']
    assert meta['versionName']==man.attrib[a+'versionName']
    assert str(meta['versionCode'])==man.attrib[a+'versionCode']
    assert not perms,perms
    report.append(dict(version=v,source_sha256=zsh,apk_sha256=ash,certificate_sha256=c,package=meta['package'],version_code=meta['versionCode'],version_name=meta['versionName'],verified_schemes=['v1','v2','v3']))
print(json.dumps(report,ensure_ascii=False,indent=2))

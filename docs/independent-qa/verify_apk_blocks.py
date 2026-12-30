#!/usr/bin/env python3
"""Read-only APK Signing Block v2/v3 content/signature check for historical artifacts.
This independent check supports standard chunked digests, not all platform policies
or proof-of-rotation checks. `apksigner verify` is still authoritative for release.
"""
import hashlib,struct,sys
from pathlib import Path
from cryptography import x509
from cryptography.hazmat.primitives import hashes,serialization
from cryptography.hazmat.primitives.asymmetric import padding,ec,dsa

MAGIC=b'APK Sig Block 42'
KNOWN={0x7109871a:'v2',0xf05368c0:'v3',0x1b93ad61:'v3.1'}

def u32(b,o=0):return struct.unpack_from('<I',b,o)[0]
def u64(b,o=0):return struct.unpack_from('<Q',b,o)[0]
def field(b,pos=0):
    n=u32(b,pos); start=pos+4; end=start+n
    if end>len(b):raise ValueError('truncated LP field')
    return b[start:end],end

def fields(b):
    pos=0
    while pos<len(b):
        f,pos=field(b,pos);yield f

def chunks_hash(parts,kind):
    hs=[]
    for p in parts:
        for i in range(0,len(p),1<<20):
            piece=p[i:i+(1<<20)];hs.append(hashlib.new(kind,b'\xa5'+struct.pack('<I',len(piece))+piece).digest())
    return hashlib.new(kind,b'\x5a'+struct.pack('<I',len(hs))+b''.join(hs)).digest()

def algorithm(a):
    if a in (0x0101,0x0102):
        h=hashes.SHA256() if a==0x0101 else hashes.SHA512();return h,padding.PSS(mgf=padding.MGF1(h),salt_length=h.digest_size)
    if a in (0x0103,0x0104):return (hashes.SHA256() if a==0x0103 else hashes.SHA512()),padding.PKCS1v15()
    if a in (0x0201,0x0202):
        h=hashes.SHA256() if a==0x0201 else hashes.SHA512();return h,ec.ECDSA(h)
    if a==0x0301:return hashes.SHA256(),None
    raise NotImplementedError(f'unsupported algorithm {a:#x}')

def verify(path):
    b=Path(path).read_bytes(); e=b.rfind(b'PK\x05\x06'); cd=u32(b,e+16)
    if not (e>=0 and b[cd-16:cd]==MAGIC):return {'path':str(path),'sha256':hashlib.sha256(b).hexdigest(),'checks':[],'note':'no APK signing block found'}
    if e+22+struct.unpack_from('<H',b,e+20)[0]!=len(b):raise ValueError('bad EOCD')
    size=u64(b,cd-24);start=cd-size-8
    if start<0 or u64(b,start)!=size:raise ValueError('bad sign block size')
    ep=bytearray(b[e:]);struct.pack_into('<I',ep,16,start)
    parts=(b[:start],b[cd:e],bytes(ep));p=start+8; checks=[]
    while p<cd-24:
        n=u64(b,p);a=u32(b,p+8);value=b[p+12:p+8+n];p+=8+n
        if a not in KNOWN:continue
        signerList,pos=field(value)
        if pos!=len(value):raise ValueError('unexpected signers bytes')
        for signer in fields(signerList):
            signed,k=field(signer)
            digests,h=field(signed);certs,h=field(signed,h);certs=list(fields(certs));cert=x509.load_der_x509_certificate(certs[0]);
            if a!=0x7109871a:
                signed_sdk=signed[h:h+8];unsigned_sdk=signer[k:k+8]
                if signed_sdk!=unsigned_sdk:raise ValueError('SDK mismatch')
                k+=8
            signatures,k=field(signer,k);encoded,k=field(signer,k)
            if k!=len(signer):raise ValueError('unexpected signer trailing bytes')
            key=cert.public_key(); actual=key.public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)
            if encoded!=actual:raise ValueError('public key mismatch')
            digest_map={u32(x):field(x,4)[0] for x in fields(digests)}
            seen=[]
            for sig in fields(signatures):
                alg=u32(sig);sig_bytes,end=field(sig,4)
                method,param=algorithm(alg)
                if alg not in digest_map:raise ValueError('digest absent')
                if method.name not in ('sha256','sha512'):raise ValueError('unsupported content hash')
                actual_digest=chunks_hash(parts,method.name)
                if actual_digest!=digest_map[alg]:raise ValueError('content digest mismatch')
                if alg in (0x0101,0x0102,0x0103,0x0104):key.verify(sig_bytes,signed,param,method)
                elif alg in (0x0201,0x0202):key.verify(sig_bytes,signed,param)
                else:key.verify(sig_bytes,signed,method)
                seen.append(hex(alg))
            if not seen:raise ValueError('signature absent')
            checks.append({'scheme':KNOWN[a],'certificate_sha256':hashlib.sha256(certs[0]).hexdigest(),'algorithms':seen,'content_digest_verified':True,'signature_verified':True})
    return {'path':str(path),'bytes':len(b),'sha256':hashlib.sha256(b).hexdigest(),'checks':checks}
if __name__=='__main__':
    import json
    for file in sys.argv[1:]:
        try: print(json.dumps(verify(file),ensure_ascii=False))
        except Exception as e:print(json.dumps({'path':file,'error':str(e)}));raise

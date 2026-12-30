"""Validate the delivered APK against the public signing identity of version 3.4.
Usage: python3 tests/verify_release.py StackAssist-3.5.apk [StackAssist-3.4.apk]
This check is for published files. Personal builds have their own signing identities.
"""
from pathlib import Path
import hashlib, os, re, subprocess, sys
sdk=Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or "")
tools=Path(os.environ.get("STACK_BUILD_TOOLS",sdk/"build-tools/35.0.0"))
signer="55a490c0936543b19a4287fbb591e027b3438d850ea74a4026e37e776003d36a"
def checked(*args):
    return subprocess.check_output([str(a) for a in args],encoding="utf-8")
def require(condition,message):
    if not condition:raise SystemExit(message)
def verify(path,code,version):
    apk=Path(path)
    require(apk.is_file(),"APK file missing")
    # Include API 24-27 in the scheme check to independently check the v2 block.
    # The app manifest still requires API 30 or newer.
    report=checked("java","-cp",tools/"lib/apksigner.jar","com.android.apksigner.ApkSignerTool",
                   "verify","--verbose","--print-certs","--min-sdk-version","24",apk)
    for scheme in ("v2","v3"):
        require(re.search(r"Verified using "+scheme+r" scheme .*: true",report),"Missing "+scheme)
    certs=re.findall(r"Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]+)",report)
    require(len(certs)==1 and certs[0].lower()==signer,"Unexpected signing certificate")
    suffix=".exe" if os.name=="nt" else ""
    checked(tools/("zipalign"+suffix),"-c","4",apk)
    info=checked(tools/("aapt2"+suffix),"dump","badging",apk)
    require("package: name='cn.local.stackassist34' versionCode='%d' versionName='%s'"%(code,version) in info,"Unexpected app ID or version")
    require("launchable-activity: name='cn.local.stackassist.MainActivity'" in info,"No entry point")
    require("android.permission.INTERNET" not in info and "application-debuggable" not in info,"Check app permissions and build type")
    print(version,"verified; APK v2 and v3; SHA256",hashlib.sha256(apk.read_bytes()).hexdigest())
if __name__=="__main__":
    require(2<=len(sys.argv)<=3,"Pass the 3.5 APK and optionally the original 3.4 APK.")
    verify(sys.argv[1],8,"3.5.0")
    if len(sys.argv)==3:
        verify(sys.argv[2],7,"3.4.0")
    print("Certificate SHA-256",signer)

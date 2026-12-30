"""Check the exact release identity, package version, APK schemes, layout and permissions.

Usage: python3 tests/verify_release.py StackAssist-4.1.apk
       python3 tests/verify_release.py StackAssist-4.1.apk StackAssist-4.0.apk
For an independent local build add --signer YOUR_CERT_SHA256 (not the release fingerprint).
"""
from pathlib import Path
import argparse, hashlib, os, re, subprocess
sdk=Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or "")
tools=Path(os.environ.get("STACK_BUILD_TOOLS",sdk/"build-tools/35.0.0"))
release_signer="bb5726b078d74e1d8fd08b6853e2aca6146c047c7cdea69ac455b73b52ac23d6"
legacy_signer="55a490c0936543b19a4287fbb591e027b3438d850ea74a4026e37e776003d36a"
def checked(*args):
    return subprocess.check_output([str(a) for a in args],encoding="utf-8")
def require(condition,message):
    if not condition:raise SystemExit(message)
def verify(path,app_id,code,version,signer):
    apk=Path(path)
    require(apk.is_file(),"APK file missing")
    report=checked("java","-cp",tools/"lib/apksigner.jar","com.android.apksigner.ApkSignerTool",
                   "verify","--verbose","--print-certs","--min-sdk-version","24",apk)
    for scheme in ("v2","v3"):
        require(re.search(r"Verified using "+scheme+r" scheme .*: true",report),"Missing "+scheme)
    certs=re.findall(r"Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]+)",report)
    require(len(certs)==1 and certs[0].lower()==signer.lower(),"Unexpected signing certificate")
    suffix=".exe" if os.name=="nt" else ""
    checked(tools/("zipalign"+suffix),"-c","4",apk)
    info=checked(tools/("aapt2"+suffix),"dump","badging",apk)
    require("package: name='%s' versionCode='%d' versionName='%s'"%(app_id,code,version) in info,"Unexpected app ID or version")
    require("launchable-activity: name='cn.local.stackassist.MainActivity'" in info,"No entry point")
    require("minSdkVersion:'30'" in info and "targetSdkVersion:'35'" in info,"Unexpected SDK range")
    require("android.permission.INTERNET" not in info and "application-debuggable" not in info,"Check app permissions and build type")
    print(version,"verified; package",app_id,"APK v2 and v3; SHA256",hashlib.sha256(apk.read_bytes()).hexdigest())
if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk");parser.add_argument("legacy",nargs="?")
    parser.add_argument("--signer",default=release_signer)
    args=parser.parse_args()
    require(re.fullmatch("[0-9a-fA-F]{64}",args.signer),"Expected a SHA-256 fingerprint")
    verify(args.apk,"cn.local.stackassist4",10,"4.1.0",args.signer)
    print("Certificate SHA-256",args.signer)
    if args.legacy:
        suffix=".exe" if os.name=="nt" else ""
        old_info=checked(tools/("aapt2"+suffix),"dump","badging",args.legacy)
        if "package: name='cn.local.stackassist4'" in old_info:
            verify(args.legacy,"cn.local.stackassist4",9,"4.0.0",args.signer)
            print("4.0 to 4.1: same package and certificate, increasing versionCode. Real upgrade not device-tested.")
        else:
            verify(args.legacy,"cn.local.stackassist34",8,"3.5.0",legacy_signer)
            print("3.5 and 4.1 are different package identities: fresh install, not in-place upgrade.")

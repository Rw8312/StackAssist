"""Build with Android SDK 35 and the JDK only. No network, Gradle or third-party modules."""
from pathlib import Path
import os, subprocess, shutil, sys, zipfile

root = Path(__file__).resolve().parent
src = root / 'app/src/main'
sdk = Path(os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or '')
tools = Path(os.environ.get('STACK_BUILD_TOOLS',sdk / 'build-tools/35.0.0'))
android = sdk / 'platforms/android-35/android.jar'
if not android.is_file():
    android = sdk / 'android-35/android.jar'
if not android.is_file() or not tools.is_dir():
    sys.exit('Install Android SDK platform 35 and build-tools 35.0.0. Set ANDROID_HOME.')
work = root/'build'
out = work/'StackAssist.apk'
for d in ('java','classes','dex'):
    dest = work/d
    if dest.exists(): shutil.rmtree(dest)
    dest.mkdir(parents=True)
win = os.name=='nt'
def run(*args):
    subprocess.run([str(a) for a in args],check=True)
def tool(name):
    return tools / (name+('.exe' if win else ''))
def jdk(name,module):
    return [name] if shutil.which(name) else ['java','-m',module]
def sdk_jar(name,*args):
    run('java','-cp',tools/'lib'/(name+'.jar'),
        'com.android.tools.r8.D8' if name=='d8' else 'com.android.apksigner.ApkSignerTool',*args)

run(tool('aapt2'),'compile','--dir',src/'res','-o',work/'res.zip')
run(tool('aapt2'),'link','-I',android,'--manifest',src/'AndroidManifest.xml',
    '--java',work/'java','-o',work/'resources.apk',work/'res.zip')
sources=sorted((src/'java').rglob('*.java'))+sorted((work/'java').rglob('*.java'))
run(*jdk('javac','jdk.compiler/com.sun.tools.javac.Main'),'-source','11','-target','11',
    '-Xlint:-options','-encoding','UTF-8','-g:none','-cp',android,'-d',work/'classes',*sources)
with zipfile.ZipFile(work/'classes.jar','w') as z:
    for path in sorted((work/'classes').rglob('*.class')):
        z.write(path,path.relative_to(work/'classes'))
sdk_jar('d8','--release','--min-api','30','--lib',android,'--output',work/'dex',work/'classes.jar')
shutil.copyfile(work/'resources.apk',work/'unsigned.apk')
with zipfile.ZipFile(work/'unsigned.apk','a') as z:
    for path in sorted((work/'dex').glob('*.dex')): z.write(path,path.name)
run(tool('zipalign'),'-f','4',work/'unsigned.apk',work/'aligned.apk')
# This key is for the developer's private sideload builds only. Never distribute it.
key = Path(os.environ.get('STACK_KEYSTORE',root/'.private/stackassist.p12'))
if not os.environ.get('STACK_PASS'):
    import secrets
    password=key.parent/'stackassist.pass'
    if 'STACK_KEYSTORE' in os.environ:
        sys.exit('Set STACK_PASS to the password for STACK_KEYSTORE')
    key.parent.mkdir(mode=0o700,parents=True,exist_ok=True)
    if not password.exists():
        if key.exists(): sys.exit('Set STACK_PASS for the existing key')
        with open(os.open(password,os.O_CREAT|os.O_EXCL|os.O_WRONLY,0o600),'w') as fp:
            fp.write(secrets.token_urlsafe(32))
    os.environ['STACK_PASS']=password.read_text().strip()
if not key.exists():
    key.parent.mkdir(mode=0o700,parents=True,exist_ok=True)
    run('keytool','-genkeypair','-alias','stack','-keystore',key,'-storetype','PKCS12',
        '-storepass:env','STACK_PASS','-keyalg','RSA','-keysize','3072','-validity','7500',
        '-dname','CN=StackAssist Local Build')
    key.chmod(0o600)
sdk_jar('apksigner','sign','--ks',key,'--ks-pass','env:STACK_PASS',
        '--v2-signing-enabled','true','--v3-signing-enabled','true','--v4-signing-enabled','false',
        '--out',out,work/'aligned.apk')
sdk_jar('apksigner','verify','--verbose','--print-certs','--min-sdk-version','24',out)
print(out)

"""Build optional Android QA packages in a fresh directory. Never modifies a device."""
import pathlib, shutil, subprocess, tempfile, sys, os
here=pathlib.Path(__file__).resolve().parent
root=here.parents[1]
with tempfile.TemporaryDirectory() as tmp:
    tmp=pathlib.Path(tmp)
    out=root/'build'/'local-test'
    out.mkdir(parents=True,exist_ok=True)
    for target,project in [('TestSurface',here/'fixture'),('TestAssistant',root)]:
        sandbox=tmp/target
        shutil.copytree(project/'app',sandbox/'app')
        shutil.copy2(root/'build.py',sandbox/'build.py')
        if target=='TestAssistant':
            for relative in ['AndroidManifest.xml','java/cn/local/stackassist/AssistService.java']:
                path=sandbox/'app'/'src'/'main'/relative
                text=path.read_text(encoding='utf8')
                if text.count('com.tencent.mm')!=1: raise RuntimeError('Review the destination package')
                path.write_text(text.replace('com.tencent.mm','cn.local.fixture').replace('com.ss.android.ugc.aweme','cn.local.fixture.unused'),encoding='utf8')
            # The fixture assistant must never replace the actual release.
            for relative in ('AndroidManifest.xml','java/cn/local/stackassist/MainActivity.java'):
                path=sandbox/'app'/'src'/'main'/relative
                text=path.read_text(encoding='utf8')
                if text.count('cn.local.stackassist4')!=1:raise RuntimeError('Review the fixture application ID')
                path.write_text(text.replace('cn.local.stackassist4','cn.local.stackassist4fixture'),encoding='utf8')
            path=sandbox/'app'/'src'/'main'/'res'/'values'/'strings.xml'
            path.write_text(path.read_text(encoding='utf8').replace('叠牌助手 4.1','叠牌助手 4.1（测试）'),encoding='utf8')
        local_env={k:v for k,v in os.environ.items() if k not in ('STACK_KEYSTORE','STACK_PASS')}
        subprocess.run([sys.executable,sandbox/'build.py'],env=local_env,check=True)
        shutil.copy2(sandbox/'build'/'StackAssist.apk',out/(target+'.apk'))
        print('Test only',out/(target+'.apk'))

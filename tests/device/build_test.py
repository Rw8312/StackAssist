"""Build optional Android QA packages in a fresh directory. Never modifies a device."""
import pathlib, shutil, subprocess, tempfile, sys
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
                path.write_text(text.replace('com.tencent.mm','cn.local.fixture'),encoding='utf8')
        subprocess.run([sys.executable,sandbox/'build.py'],check=True)
        shutil.copy2(sandbox/'build'/'StackAssist.apk',out/(target+'.apk'))
        print('Test only',out/(target+'.apk'))

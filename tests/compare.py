"""Compare 2.0 and 3.0 on identical input arrays. No APK or phone needed."""
import sys, pathlib, tempfile, subprocess, shutil
where=pathlib.Path(__file__).resolve().parent
compiler=['javac'] if shutil.which('javac') else ['java','-m','jdk.compiler/com.sun.tools.javac.Main']
def run(root,old):
    src=pathlib.Path(root)/'app/src/main/java/cn/local/stackassist'
    with tempfile.TemporaryDirectory() as d:
        f=pathlib.Path(d)/'Measure.java'
        code=(where/'compare'/'Measure.java').read_text(encoding='utf8')
        if old:
            code=code.replace("V3=true","V3=false").replace("Vision.Frames frames=new Vision.Frames();","").replace("frames.read(frame,frame.length/W)","Replay.get(frame)")
        f.write_text(code,encoding='utf8')
        units=[src/(x+'.java') for x in ['Vision','Planner','Forecast','Underlay','AutoPlay']]
        if (src/'Tempo.java').is_file():units.append(src/'Tempo.java')
        subprocess.run(compiler+['-encoding','UTF-8','-d',d]+units+[pathlib.Path(root)/'tests'/x for x in ['EngineTest.java','Replay.java']]+[f],check=True)
        r=subprocess.run(['java','-Xms256m','-Xmx384m','-cp',d,'cn.local.stackassist.Measure']+sys.argv[2:],check=True,stdout=subprocess.PIPE,encoding='utf8')
        print('2.0' if old else '3.0')
        for l in r.stdout.splitlines():
            if not l.startswith('RESULT '):print(l,flush=True)
        return [l for l in r.stdout.splitlines() if l.startswith('RESULT ')]
if len(sys.argv)!=5:sys.exit('compare.py V2_PROJECT GREEN_SIMPLE.png GREEN_DENSE.png PURPLE.png')
ref=run(sys.argv[1],True)
actual=run(where.parent,False)
if len(actual)!=3 or ref!=actual:sys.exit('Different game reading or move')
print('Same readings and moves on all six frames.')

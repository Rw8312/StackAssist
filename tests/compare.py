"""Replay the accuracy suites on the two source trees using identical inputs."""
import sys, pathlib, tempfile, subprocess, shutil
where=pathlib.Path(__file__).resolve().parent
compiler=['javac'] if shutil.which('javac') else ['java','-m','jdk.compiler/com.sun.tools.javac.Main']
def run(root):
    src=pathlib.Path(root)/'app/src/main/java/cn/local/stackassist'
    with tempfile.TemporaryDirectory() as d:
        units=[src/(x+'.java') for x in ['Vision','Planner','Forecast','Underlay','AutoPlay','Tempo']]
        if (src/'ColorReference.java').is_file():units.append(src/'ColorReference.java')
        tests=[where/(x+'.java') for x in ['EngineTest','Replay','Generalization']]
        if (src/'DeepPlan.java').is_file():
            units.append(src/'DeepPlan.java')
            tests.append(where/'Accuracy.java')
        else:
            compat=pathlib.Path(d)/'Accuracy.java'
            compat.write_text((where/'Accuracy.java').read_text(encoding='utf8').replace('DeepPlan.solve(s).first.tile','Planner.plan(s,false).tile'),encoding='utf8')
            tests.append(compat)
        subprocess.run(compiler+['-encoding','UTF-8','-d',d]+units+tests,check=True)
        print('Sources',root,flush=True)
        for name in ['Accuracy','Generalization']:
            subprocess.run(['java','-Xmx384m','-cp',d,'cn.local.stackassist.'+name]+sys.argv[2:],check=True)
if len(sys.argv)!=5:sys.exit('compare.py V3_PROJECT GREEN_SIMPLE.png GREEN_DENSE.png PURPLE.png')
run(sys.argv[1])
run(where.parent)

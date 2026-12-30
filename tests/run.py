from pathlib import Path
import subprocess, shutil, tempfile, sys
root=Path(__file__).resolve().parents[1]
src=root/'app/src/main/java/cn/local/stackassist'
compiler=['javac'] if shutil.which('javac') else ['java','-m','jdk.compiler/com.sun.tools.javac.Main']
files=[src/(name+'.java') for name in ('DeepPlan','Execution','MultiTap','ColorReference','Vision','Planner','Underlay','Forecast','AutoPlay','Tempo')]
with tempfile.TemporaryDirectory() as d:
    subprocess.run(compiler+['-encoding','UTF-8','-d',d]+files+sorted((root/'tests').glob('*.java')),check=True)
    def run(name,*args):
        subprocess.run(['java','-Xmx256m','-cp',d,'cn.local.stackassist.'+name,*args],check=True)
    if sys.argv[1:2]==["--independent"]:
        run("IndependentQA",*sys.argv[2:])
        sys.exit(0)
    if sys.argv[1:2]==["--tools"]:
        run("ToolStates",*sys.argv[2:])
        sys.exit(0)
    if sys.argv[1:2]==["--resume"]:
        run("ResumeReplay",*sys.argv[2:])
        sys.exit(0)
    if sys.argv[1:2]==["--paired"]:
        run("Paired",*sys.argv[2:])
        sys.exit(0)
    if sys.argv[1:2]==['--trace']:
        run('StrategyTrial',str(int(sys.argv[2])))
        sys.exit(0)
    run('Regression40')
    run('EngineTest')
    run('SpeedTest')
    run('Sequence')
    run('MultiTest',*sys.argv[1:])
    run('RouteTest',*sys.argv[1:])
    run('DepthTest',*sys.argv[1:])
    run('StrategyTrial')
    if sys.argv[1:]:
        run('Replay',*sys.argv[1:])
        run('Accuracy',*sys.argv[1:])
        run('Generalization',*sys.argv[1:])

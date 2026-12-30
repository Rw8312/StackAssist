package cn.local.stackassist;

/** All delays are milliseconds. No Android dependency, deterministic unit tests. */
final class LegacyTempo {
    enum Mode {
        FAST("极速",360,225,355,36),
        BALANCED("均衡",460,340,490,48),
        STEADY("稳妥",630,610,800,65);
        final String label;
        final int gap,ordinary,clear,press;
        Mode(String label,int gap,int ordinary,int clear,int press) {
            this.label=label;this.gap=gap;this.ordinary=ordinary;this.clear=clear;this.press=press;
        }
        static Mode of(int pref){
            return pref==1?BALANCED:pref==2?STEADY:FAST;
        }
    }
    final Mode mode;
    private int floor,penalty,streak;
    private int pauseExtra,limited,singles,losses;
    private long began=-1, sum;
    private int verified;
    LegacyTempo(Mode m){mode=m;floor=m.gap;}
    int gap(){return floor;}
    long delay(long request,long sinceLastCapture){
        return Math.max(request,Math.max(0,floor-sinceLastCapture));
    }
    void tooSoon(){
        // Learn a conservative minimum from the system response for this run.
        floor=Math.min(1400,Math.max(530,floor+155));
        slow();
    }
    void slow(){
        streak=0;
        if(mode!=Mode.STEADY)penalty=Math.min(310,penalty+90);
    }
    void verified(long now,boolean level){verified(now,level,1);}
    void verified(long now,boolean level,int count){
        if(count<1){began=-1;return;}
        if(!level && began>=0 && now>began){
            sum+=now-began;verified+=count;
        }
        began=-1;
        if(singles>0)singles--;else if(limited>0)limited--;
        if(++streak>=3){
            penalty=Math.max(0,penalty-35);pauseExtra=Math.max(0,pauseExtra-10);
            losses=0;streak=0;
        }
    }
    // Independent OS gestures. The delay starts when Android finishes
    // delivering the previous tap, not when the request was submitted.
    int quiet(boolean nextSet){
        return (mode==Mode.FAST?(nextSet?108:44):(nextSet?155:85))+pauseExtra;
    }
    int settleSequence(boolean reveal){
        return (mode==Mode.FAST?(reveal?240:310):mode.clear)+penalty;
    }
    int groupLimit(){
        if(singles>0 || mode==Mode.STEADY)return 0;
        return mode==Mode.FAST && limited==0?2:1;
    }
    void missed(boolean empty){
        slow();
        pauseExtra=Math.min(100,pauseExtra+32);
        limited=3;
        if(++losses>=2 || empty)singles=3;
    }
    void start(long now){if(began<0)began=now;}
    String label(){
        if(verified==0)return mode.label;
        long tenths=(sum+50L*verified)/(100L*verified);
        return mode.label+" "+(tenths/10)+"."+(tenths%10)+"秒/张";
    }
    int after(boolean clears) {return (clears?mode.clear:mode.ordinary)+penalty;}
    int rescan(boolean valid,boolean level) {
        if(mode==Mode.STEADY || level)return 650;
        if(!valid)return Math.max(300,penalty+220);
        return 65;
    }
    boolean single(boolean clears){
        return mode==Mode.FAST || (mode==Mode.BALANCED && !clears);
    }
    int press(boolean retry){return retry?65:mode.press;}
}

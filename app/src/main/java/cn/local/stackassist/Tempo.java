package cn.local.stackassist;

/** One automatic policy. Learn from confirmed groups, not from delivery callbacks.
 * Timing parameters are local to the run. All values are in milliseconds. */
final class Tempo {
    private int gap=360,penalty,cleanCaptures;
    private int interval=128,minInterval=80,limited,singles,misses,verified;
    private long began=-1,sum;
    int gap(){return gap;}
    long delay(long request,long elapsed){return Math.max(request,Math.max(0,gap-elapsed));}
    void tooSoon(){cleanCaptures=0;gap=Math.min(1400,Math.max(530,gap+155));slow();}
    // A transient platform throttle need not penalize every later move.
    // Only sustained successful captures reduce the gap, never below baseline.
    void captureOk(){
        if(++cleanCaptures>=6){gap=Math.max(360,gap-35);cleanCaptures=0;}
    }
    void slow(){cleanCaptures=0;penalty=Math.min(285,penalty+55);}
    int interval(){return interval;}
    int window(){return singles>0?0:limited>0?3:6;}
    void missed(boolean empty){
        misses++;limited=4;
        minInterval=Math.min(208,Math.max(minInterval,interval+24));
        interval=Math.min(224,Math.max(interval+44,minInterval));
        if(misses>=2 || empty)singles=3;
        slow();
    }
    void groupResult(boolean complete,boolean clean,boolean empty){
        if(!complete){missed(empty);return;}
        if(!clean){
            // A delayed animation does not prove that a tap was lost.
            slow();return;
        }
        if(limited>0)limited--;
        interval=Math.max(minInterval,interval-8);penalty=Math.max(0,penalty-20);
        misses=0;
    }
    void verified(long now,boolean level,int count){
        if(count>0 && !level && began>=0 && now>began){sum+=now-began;verified+=count;}
        began=-1;
        if(count==1 && singles>0)singles--;
        if(count>0)penalty=Math.max(0,penalty-8);
    }
    void cancelTiming(){began=-1;}
    void start(long now){if(began<0)began=now;}
    int press(boolean retry){return retry?65:36;}
    int quiet(boolean nextSet){return (nextSet?Math.max(144,interval+16):interval)-press(false);}
    int settleSequence(){return 310+penalty;}
    int after(boolean clears){return (clears?355:225)+penalty;}
    int rescan(boolean valid,boolean level){return level?650:valid?65:Math.max(300,penalty+220);}
    String label(){
        if(verified==0)return "自动";
        long hundredths=(sum+5L*verified)/(10L*verified);
        return (hundredths/100)+"."+(hundredths%100<10?"0":"")+(hundredths%100)+"秒/张";
    }
}

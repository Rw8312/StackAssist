package cn.local.stackassist;

import static cn.local.stackassist.Vision.*;
import java.util.*;

/** Beam over legal triples, not over screen events. All conditioning on a hint
 * stays in the search. A physical action can reference only an original Tile. */
final class DeepPlan {
    static final int DEPTH=12, WIDTH=8, MAX_EXPANSIONS=1100;
    final List<Tile[]> visible=new ArrayList<>();
    final Planner.Move first;
    final int depth;
    int certain(){return visible.size();}
    int projected(){return depth-certain();}
    String label(){
        if(depth==0)return "观察下层";
        return projected()==0?"明牌 "+certain()+" 组":"明 "+certain()+" 组 · 预计另 "+projected()+" 组";
    }
    static DeepPlan solve(Scan s){
        Planner.Move baseline=Planner.plan(s,false);
        if(baseline.tile==null || !s.good())return new DeepPlan(s,baseline,null);
        return new DeepPlan(s,baseline,new Search(s,baseline).run());
    }
    private DeepPlan(Scan s,Planner.Move base,State finish){
        if(finish==null){depth=0;first=explore(s,base);return;}
        depth=finish.depth;
        State[] order=new State[depth];
        for(State p=finish;p.parent!=null;p=p.parent)order[p.depth-1]=p;
        for(State node:order){
            if(node.conditional)break;
            Tile[] group=new Tile[node.picks.length];
            for(int j=0;j<group.length;j++)group[j]=s.board.get(node.picks[j]);
            visible.add(group);
        }
        if(!visible.isEmpty()){
            Tile[] g=visible.get(0);
            first=new Planner.Move(s,g[0],g.length==1?"补齐槽内一对":"明牌可消");
        }else{
            // A conditional plan can only suggest a currently bright blocker.
            int choice=order[0].picks[0];
            first=choice<s.board.size()?
                new Planner.Move(s,s.board.get(choice),"移开遮挡后重看"):base;
        }
    }
    // No complete route is visible. Prefer new information while preserving
    // a pair and emergency access to a side stack. Do not consume isolated
    // last tiles if another source can actually expose a new choice.
    private static Planner.Move explore(Scan s,Planner.Move base){
        int occupied=s.rack.size();
        if(base.tile==null || occupied>=6 || base.forecast)return base;
        int[] held=new int[s.groups+1],visible=new int[s.groups+1];
        int pairs=0;
        for(Tile t:s.rack)if(++held[t.group]==2)pairs++;
        for(Tile t:s.board)visible[t.group]++;
        Tile pick=null;double best=-1e6;
        for(int i=0;i<s.board.size();i++){
            Tile t=s.board.get(i);
            int h=held[t.group];
            if(occupied==5 && h==0 && pairs==0)continue;
            if(t.uncover<.32 && !t.reserve)continue;
            int seen=0;
            for(Underlay.Hint hint:s.hints)if(hint.blockers.length==1 && hint.blockers[0]==i)seen++;
            double v=Math.min(t.uncover,4)*1.7 + t.fit + Planner.value(t)*.08;
            if(t.uncover<.32)v-=10;
            v+=h*(occupied>=4?5:2)+ (visible[t.group]>1?1:0);
            v-=seen*(occupied>=3?12:5);
            if(t.reserve)v+=occupied>=4?4:-2;
            if(v>best){best=v;pick=t;}
        }
        return pick==null?base:new Planner.Move(s,pick,"探查下层");
    }
    private static final class State {
        final State parent;
        final int depth;
        final BitSet used;
        final int[] held;
        final int[] picks;
        int filled;
        boolean conditional;
        double score;
        State(Scan s){
            depth=0;parent=null;picks=null;used=new BitSet();
            held=new int[s.groups+1];filled=s.rack.size();
            for(Tile t:s.rack)held[t.group]++;
        }
        State(State prev,int[] picks){
            parent=prev;depth=prev.depth+1;used=(BitSet)prev.used.clone();
            held=prev.held.clone();filled=prev.filled;this.picks=picks;
            conditional=prev.conditional;
        }
    }
    private static final class Search {
        final Scan s;
        final int n;
        final int[] type;
        final int[][] tiles,hints;
        final double[] quality;
        final int preferred;
        final ArrayList<State> next=new ArrayList<>();
        final int[] choices=new int[3], scratch=new int[8];
        int expansions;
        Search(Scan s,Planner.Move baseline){
            this.s=s;n=s.board.size();preferred=s.board.indexOf(baseline.tile);
            int[] seen=new int[s.groups+1],held=new int[s.groups+1],under=new int[s.groups+1];
            type=new int[n+s.hints.size()];
            for(Tile t:s.rack)held[t.group]++;
            for(int i=0;i<n;i++)seen[type[i]=s.board.get(i).group]++;
            for(int i=0;i<s.hints.size();i++)under[type[n+i]=s.hints.get(i).group]++;
            quality=new Forecast(s,held,seen).utility;
            tiles=new int[seen.length][];hints=new int[seen.length][];
            for(int i=1;i<seen.length;i++){tiles[i]=new int[seen[i]];hints[i]=new int[under[i]];}
            Arrays.fill(seen,0); Arrays.fill(under,0);
            for(int i=0;i<n;i++){
                int g=type[i],j=seen[g]++;
                while(j>0 && quality[i]>quality[tiles[g][j-1]]){tiles[g][j]=tiles[g][j-1];j--;}
                tiles[g][j]=i;
            }
            for(int i=n;i<type.length;i++)hints[type[i]][under[type[i]]++]=i;
        }
        State run(){
            State[] beam={new State(s)};
            State best=null;
            for(int depth=0;depth<DEPTH && expansions<MAX_EXPANSIONS;depth++){
                next.clear();
                for(State state:beam){
                    if(expansions>=MAX_EXPANSIONS)break;
                    expand(state);
                }
                if(next.isEmpty())break;
                beam=next.toArray(new State[0]);
                if(best==null || beam[0].score>best.score)best=beam[0];
            }
            return best;
        }
        void expand(State state){
            boolean any=false;
            for(int g=1;g<tiles.length;g++){
                int need=3-state.held[g];
                if(need<1 || need>3 || state.filled+need>7)continue;
                int k=0,alt=-1;
                for(int a:tiles[g])if(!state.used.get(a)){
                    if(k==need){alt=a;break;}choices[k++]=a;
                }
                if(k!=need)continue;
                any=true;
                add(state,g,need,need,1);
                // Compare which duplicate to retain when different choices
                // expose different lower cards. Keep ordering deterministic.
                if(alt>=0 && s.hints.size()>0){
                    int old=choices[k-1];choices[k-1]=alt;
                    add(state,g,need,need,1);choices[k-1]=old;
                }
            }
            if(any)return;
            // When no visible set fits, consider ways to free a match.
            for(int g=1;g<tiles.length;g++){
                int need=3-state.held[g],k=0;
                if(need<1 || need>3 || hints[g].length==0 || state.filled+need>7)continue;
                for(int a:tiles[g])if(!state.used.get(a) && k<need)choices[k++]=a;
                if(k<need)combinations(state,g,need,k,k,0,1);
            }
        }
        void combinations(State p,int g,int need,int direct,int used,int from,double confidence){
            if(used==need){add(p,g,need,direct,confidence);return;}
            int tried=0;
            for(int j=from;j<hints[g].length && tried<5 && expansions<MAX_EXPANSIONS;j++){
                int id=hints[g][j];
                if(p.used.get(id))continue;
                Underlay.Hint h=s.hints.get(id-n);
                if(h.confidence<.74)continue;
                tried++;choices[used]=id;
                combinations(p,g,need,direct,used+1,j+1,confidence*h.confidence);
            }
        }
        void add(State p,int g,int need,int direct,double confidence){
            if(expansions>=MAX_EXPANSIONS || need<1 || need>3)return;
            expansions++;
            int len=0;
            // Union of prerequisites; exclude already removed and shared blockers.
            for(int j=direct;j<need;j++){
                for(int b:s.hints.get(choices[j]-n).blockers){
                    if(p.used.get(b))continue;
                    boolean included=false;
                    for(int i=0;i<len;i++)if(scratch[i]==b)included=true;
                    if(included)continue;
                    if(type[b]==g){
                        boolean goal=false;
                        for(int i=0;i<direct;i++)if(choices[i]==b)goal=true;
                        if(!goal)return;
                        continue;
                    }
                    if(len+need+p.filled>=7)return;
                    scratch[len++]=b;
                }
            }
            for(int j=0;j<need;j++)scratch[len++]=choices[j];
            int peak=p.filled+len;
            if(peak>7 || (peak==7 && confidence<.86))return;
            if(need!=direct && p.depth==0 && scratch[0]>=n)return;
            double benefit=0;
            State st=new State(p,Arrays.copyOf(scratch,len));
            st.conditional|=need!=direct;
            for(int i:st.picks){
                if(st.used.get(i))return;
                st.used.set(i);
                if(i<n)benefit+=quality[i];
                st.filled++;
                if(++st.held[type[i]]==3){st.held[type[i]]=0;st.filled-=3;}
                if(st.filled>6)return;
            }
            // Guaranteed reductions first. Penalize extra occupancy, uncertain
            // dependencies and use of the final cell. Reward early exposure.
            double reward=(st.conditional?44:105) + 9*(p.filled-st.filled)
                - 6*(len-need) - 31*(1-confidence) - (peak==7?6:0)
                + Math.min(20,benefit/len)*.55;
            st.score=p.score+reward/(1+.12*p.depth);
            if(p.depth==0)st.score+=((st.picks[0]==preferred)?1.6:0)+p.held[g]*3;
            for(int i=0;i<next.size();i++)if(next.get(i).used.equals(st.used)){
                if(next.get(i).score>=st.score)return;
                next.remove(i);break;
            }
            int rank=0;
            while(rank<next.size() && next.get(rank).score>=st.score)rank++;
            if(rank>=WIDTH)return;
            next.add(rank,st);
            if(next.size()>WIDTH)next.remove(WIDTH);
        }
    }
}

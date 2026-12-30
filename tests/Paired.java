package cn.local.stackassist;
public class Paired {
 public static void main(String[] args){
   int seed=args.length>0?Integer.parseInt(args[0]):170119;
   int count=args.length>1?Integer.parseInt(args[1]):1000;
   int error=args.length>2?Integer.parseInt(args[2]):10;
   for(int[] spec:new int[][]{{10,10},{12,9},{14,12}}){
     int old=0,now=0,better=0,worse=0;
     for(int i=0;i<count;i++){
       StrategyTrial t=new StrategyTrial(spec[0],spec[1],seed+i);
       boolean a=t.clear(1,65,error),b=t.clear(2,65,error);
       if(a)old++;if(b)now++;
       if(a&&!b)worse++;if(!a&&b)better++;
     }
     System.out.printf("types=%d stacks=%d seed=%d N=%d error=%d before=%d now=%d improvements=%d regressions=%d%n",spec[0],spec[1],seed,count,error,old,now,better,worse);
   }
 }
}

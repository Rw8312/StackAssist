package cn.local.stackassist;

import java.util.Arrays;

/** Optional bounded correction for small changes in color balance or brightness.
 * Measure only the three blue controls and their white lettering. Only the vision
 * stage consumes corrected pixels. No missing game anchor can enable tapping. */
final class ColorReference {
    private final int[][] bins=new int[4][256];
    private int[] buffer;
    private static int percentile(int[] bucket,int n,int percent){
        int target=(n*percent+99)/100;
        for(int i=0;i<256;i++)if((target-=bucket[i])<=0)return i;
        return 255;
    }
    private static boolean blue(int r,int g,int b) {
        // Display P3 blue loses much of its red component in an sRGB bitmap.
        // Check both colour separations even when the red channel clips.
        return r<=115 && g>=121 && g<=195 && b>=185 && g>r+44 && b>g+37;
    }
    // A spent tool keeps the same blue face and lettering at half brightness.
    static boolean dimBlue(int r,int g,int b) {
        return r<=65 && g>=56 && g<=104 && b>=92 && b<=152 &&
                g-r>=20 && b-g>=21 && b-r>=51;
    }
    private static int[] lut(double factor,int shift){
        int[] table=new int[256];
        for(int i=0;i<256;i++)table[i]=Math.min(255,(int)(i*factor+.5))<<shift;
        return table;
    }
    private static double gain(int high,double exposure) {
        return high>=252 ? exposure : 255.0/high;
    }
    int[] apply(int[] data,int height) {
        final int w=Vision.W;
        int bottom=-1;
        // Require three separated bands at the same height, even with a gesture bar.
        for(int y=height-2;y>=height*2/3;y-=3){
            boolean ok=true;
            for(int x=116;x<=484;x+=184){
                int count=0,dim=0;
                for(int j=y*w+x-42;j<=y*w+x+42;j+=4){
                    int p=data[j];
                    if(blue(p>>16&255,p>>8&255,p&255))count++;
                    else if(dimBlue(p>>16&255,p>>8&255,p&255))dim++;
                }
                if(count<5 && dim<5){ok=false;break;}
            }
            if(ok){bottom=y;break;}
        }
        if(bottom<0)return data;
        for(int[] a:bins)Arrays.fill(a,0);
        int white=0,ink=0;
        for(int x=116;x<=484;x+=184) {
            int base=ink, labels=white;
            int unlit=0;
            for(int y=bottom;y>=bottom-84;y-=4)for(int j=y*w+x-42;j<=y*w+x+42;j+=4) {
                int p=data[j];
                if(dimBlue(p>>16&255,p>>8&255,p&255))unlit++;
            }
            // Only the active buttons provide absolute white and blue references.
            if(unlit>=140)continue;
            for(int y=bottom;y>=bottom-84;y-=2) for(int j=y*w+x-42;j<=y*w+x+42;j+=2) {
                int p=data[j],r=p>>16&255,g=p>>8&255,b=p&255;
                if(blue(r,g,b)){bins[3][g]++;ink++;}
                else if(r>=175 && g>=175 && b>=175 && Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<40){
                    bins[0][r]++;bins[1][g]++;bins[2][b]++;white++;
                }
            }
            if(ink-base<280 || white-labels<20)return data;
        }
        if(white<20 || ink<280)return data;
        int r=percentile(bins[0],white,99),g=percentile(bins[1],white,99),b=percentile(bins[2],white,99);
        int mid=percentile(bins[3],ink,50);
        if(Math.min(r,Math.min(g,b))<224 || mid<142 || mid>180)return data;
        boolean bright=mid>=166 && Math.min(r,Math.min(g,b))>=252;
        if(!bright && Math.min(r,Math.min(g,b))>=252)return data;
        double exposure=bright?162.0/mid:1.;
        int[] red=lut(gain(r,exposure),16),green=lut(gain(g,exposure),8),blue=lut(gain(b,exposure),0);
        if(buffer==null || buffer.length!=data.length)buffer=new int[data.length];
        for(int i=0;i<data.length;i++){
            int p=data[i];buffer[i]=0xff000000|red[p>>16&255]|green[p>>8&255]|blue[p&255];
        }
        return buffer;
    }
    void release(int[] current){if(buffer==current)Arrays.fill(buffer,0);}
}

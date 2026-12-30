package cn.local.stackassist;
import static cn.local.stackassist.Replay.*;
import static cn.local.stackassist.Accuracy.*;
import java.util.*;
import java.awt.image.BufferedImage;
/** A second, fixed-seed set of mild independent channel gains plus quantization
 * and resampling. No test input or intermediate image is sent to the device. */
public class Generalization {
    public static void main(String[] args) throws Exception {
        Random seed=new Random(241231L);
        int total=0;
        TreeMap<String,Integer> counts=new TreeMap<>();
        for(int i=0;i<3;i++){
            BufferedImage source=read(args[i]);
            for(int j=0;j<60;j++){
                int width=400+seed.nextInt(1051);
                int[] input=pixels(scale(source,width));
                double gain=.925+seed.nextDouble()*.14;
                int[] changed=cast(input,gain-.018+.036*seed.nextDouble(),gain-.018+.036*seed.nextDouble(),gain-.018+.036*seed.nextDouble());
                int mask=(j%2==0)?0xfffefefe:0xfffcfcfc;
                for(int k=0;k<changed.length;k++)changed[k]&=mask;
                String r=check(get(changed),i);
                counts.put(r,counts.getOrDefault(r,0)+1);
                total++;
            }
        }
        System.out.println("Additional "+total+" variations "+counts);
    }
}

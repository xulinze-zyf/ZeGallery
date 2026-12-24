package app.shiguang.local;

import java.util.*;

/** One 9x8 RGB sample per photo, compared to a stable reference for each candidate group. */
final class Comparison {
 // Average each region instead of sampling isolated pixels on large, detailed pictures.
 static Sample fromPixels(int id,int width,int height,int[] pixels){
  int[] grid=new int[72];
  for(int gy=0;gy<8;gy++)for(int gx=0;gx<9;gx++){
   int left=gx*width/9,right=Math.max(left+1,(gx+1)*width/9);
   int top=gy*height/8,bottom=Math.max(top+1,(gy+1)*height/8);
   long r=0,g=0,b=0,n=(bottom-top)*(right-left);
   for(int y=top;y<bottom;y++)for(int x=left;x<right;x++){
    int pixel=pixels[y*width+x];
    r+=(pixel>>16)&255;g+=(pixel>>8)&255;b+=pixel&255;
   }
   grid[gy*9+gx]=(int)(((r/n)<<16)|((g/n)<<8)|(b/n));
  }
  return new Sample(id,width,height,grid);
 }
 static final class Sample {
  final int id;
  final long hash;
  final double ratio;
  final int[] rgb;
  Sample(int id,int width,int height,int[] rgb){
   this.id=id;this.rgb=rgb;
   if(rgb.length!=72||width<=0||height<=0)throw new IllegalArgumentException();
   ratio=width/(double)height;
   long h=0;
   for(int n=0;n<72;n++)if(n%9!=8)h=(h<<1)|(light(rgb[n])>light(rgb[n+1])?1:0);
   hash=h;
  }
  private static int light(int c){return ((c>>16)&255)*3+((c>>8)&255)*6+(c&255);}
  boolean like(Sample other){
   if(Math.max(ratio,other.ratio)>1.04*Math.min(ratio,other.ratio)||Long.bitCount(hash^other.hash)>5)return false;
   int sum=0;
   for(int n=0;n<72;n++){
    for(int shift=0;shift<=16;shift+=8)sum+=Math.abs(((rgb[n]>>shift)&255)-((other.rgb[n]>>shift)&255));
    if(sum>72*3*13)return false;
   }
   return true;
  }
 }
 // Six disjoint bands guarantee a common bucket if at most five comparison bits differ.
 private final Map<Integer,List<Sample>> buckets=new HashMap<>();
 private final Map<Sample,List<Integer>> groups=new LinkedHashMap<>();
 static int key(long hash,int band){return (band<<11)|(int)((hash>>>(band*11))&2047L);}
 void add(Sample s){
  Set<Sample> seen=new HashSet<>();
  for(int i=0;i<6;i++){
   List<Sample> refs=buckets.get(key(s.hash,i));
   if(refs==null)continue;
   for(Sample ref:refs)if(seen.add(ref)&&ref.like(s)){
    List<Integer> ids=groups.get(ref);
    if(ids==null){ids=new ArrayList<>();ids.add(ref.id);groups.put(ref,ids);}
    ids.add(s.id);return;
   }
  }
  for(int i=0;i<6;i++)buckets.computeIfAbsent(key(s.hash,i),k->new ArrayList<>()).add(s);
 }
 String json(){return groups.values().toString();}
}

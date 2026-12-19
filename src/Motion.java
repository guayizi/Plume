package app.plume.install;

final class Motion {
    static final int SUCCESS_MS=540;
    static float phase(float t,float start,float end){
        float x=Math.max(0,Math.min(1,(t-start)/(end-start)));
        return x*x*(3-2*x);
    }
    static float fillRadius(float width,float radius){
        return Math.min(radius,Math.max(0,width)*.5f);
    }
    static float shrink(float t){return phase(t,0,.42f);}
    static float travel(float t){return phase(t,.32f,.94f);}
    static float caption(float t){return phase(t,.64f,1);}
    static boolean collapsed(int opened,boolean moving,int height,int clip){
        return opened==0&&!moving&&height==0&&clip==0;
    }
    static int tint(int base,int color,int weight,int alpha){
        int out=alpha<<24;
        for(int shift=0;shift<=16;shift+=8){
            int a=(base>>>shift)&255,b=(color>>>shift)&255;
            out|=((a*(100-weight)+b*weight+50)/100)<<shift;
        }
        return out;
    }
    static float lift(float start,float t){
        float f=Math.min(1f,Math.max(0f,t));
        return start*(1-f*f*(3-2*f));
    }
    static int seconds(long left){return (int)((Math.max(0,left)+999)/1000);}
    static float fraction(long left,long length){return length<=0?0:Math.max(0f,Math.min(1f,left/(float)length));}
    static int duration(int base,int speed){return Math.round(base*(speed==0?.72f:speed==2?1.35f:1f));}
    static boolean dismiss(float y,float height,float density){
        return y>=Math.min(height*.32f,112*density);
    }
    static int alpha(int transparency){return Math.round(255*(100-Math.min(36,Math.max(0,transparency)))/100f);}
}

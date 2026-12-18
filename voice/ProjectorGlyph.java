package pin.live;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Solid green shapes on a black field. No caption, no button plate, no gray edge. */
public final class ProjectorGlyph extends View {
    /** Full green. Use solid shapes for the projector. */
    static final int INK=0xff00ff00;
    static final int FIELD=0xff000000;
    /** Smallest shape edge, as a fraction of the short side. */
    static final float MIN_PART=0.10f;
    private int volumeFeedback;
    void setVolumeFeedback(int value){volumeFeedback=value;invalidate();}
    private final Paint paint=new Paint();
    private ProjectorScreen.Kind kind=ProjectorScreen.Kind.NONE;

    public ProjectorGlyph(Context context){
        super(context);
        paint.setAntiAlias(false);
        paint.setDither(false);
        paint.setFilterBitmap(false);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(INK);
        setBackgroundColor(FIELD);
        setClickable(true);
        setFilterTouchesWhenObscured(true);
        setStateListAnimator(null);
    }

    void setKind(ProjectorScreen.Kind next){
        kind=next;
        invalidate();
    }

    ProjectorScreen.Kind kind(){return kind;}

    boolean crisp(){return !paint.isAntiAlias() && !paint.isDither() && paint.getColor()==INK;}

    /** Head, stem, base. Each entry is left, top, width, height in short-side fractions. */
    static float[][] micParts(){
        return new float[][]{
            {-0.22f,-0.48f,0.44f,0.44f},
            {-0.07f,-0.02f,0.14f,0.16f},
            {-0.28f,0.16f,0.56f,0.14f}
        };
    }

    static float[][] stopParts(){
        return new float[][]{{-0.22f,-0.22f,0.44f,0.44f}};
    }

    static boolean partsHold(float[][] parts){
        if(parts==null||parts.length==0)return false;
        for(float[] part:parts){
            if(part.length!=4||part[2]<MIN_PART||part[3]<MIN_PART)return false;
        }
        return true;
    }

    @Override protected void onDraw(Canvas canvas){
        canvas.drawColor(FIELD);
        if(kind==ProjectorScreen.Kind.NONE)return;
        float[][] parts;
        switch(kind){
            case MIC: parts=micParts();break;
            case WAIT: parts=new float[][]{{-.34f,-.07f,.14f,.14f},{-.07f,-.07f,.14f,.14f},{.20f,-.07f,.14f,.14f}};break;
            case KEY: parts=new float[][]{{-.42f,-.19f,.38f,.38f},{-.04f,-.06f,.45f,.12f},{.28f,.05f,.13f,.17f},{.08f,.05f,.11f,.12f}};break;
            default: parts=stopParts();
        }
        float shortSide=Math.min(getWidth(),getHeight());
        float cx=getWidth()/2f;
        float cy=getHeight()/2f;
        if(kind==ProjectorScreen.Kind.STOP && volumeFeedback!=0){
            float y=cy+.30f*shortSide;
            float w=.10f*shortSide;
            if(volumeFeedback<0){
                canvas.drawRect(cx-3*w,y,cx+3*w,y+w,paint);
            }else{
                int count=Math.min(7,(volumeFeedback+19)/20);
                for(int i=0;i<count;i++){
                    float x=cx+(i-(count-1)/2f)*1.35f*w;
                    canvas.drawRect(x-w/2,y,x+w/2,y+w,paint);
                }
            }
        }
        for(int i=0;i<parts.length;i++){
            float[] part=parts[i];
            float left=cx+part[0]*shortSide;
            float top=cy+part[1]*shortSide;
            float right=left+part[2]*shortSide;
            float bottom=top+part[3]*shortSide;
            if(kind==ProjectorScreen.Kind.MIC && i==0){
                float radius=part[2]*shortSide/2f;
                canvas.drawRoundRect(left,top,right,bottom,radius,radius,paint);
            }else if(kind==ProjectorScreen.Kind.KEY && i==0){
                float x=(left+right)/2f;
                canvas.drawCircle(x,cy,.19f*shortSide,paint);
                paint.setColor(FIELD);
                canvas.drawCircle(x,cy,.075f*shortSide,paint);
                paint.setColor(INK);
            }else canvas.drawRect(left,top,right,bottom,paint);
        }
    }
}

package app.duemate.local;

import android.graphics.*;

final class Dial {
    // One clockwise lap tracks the final 24 hours. The marker reaches noon at the deadline.
    static Bitmap draw(long left, int accent, boolean active) {
        Bitmap bitmap=Bitmap.createBitmap(264,264,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);
        canvas.scale(2.64f,2.64f);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x30000000);
        canvas.drawCircle(50,50,43,p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0x35ffffff);
        canvas.drawCircle(50,50,43,p);
        if(!active)return bitmap;
        float fraction=Math.max(0f,Math.min(1f,1f-left/86400000f));
        float sweep=360f*fraction;
        p.setColor(accent);
        canvas.drawArc(7,7,93,93,-90,sweep,false,p);
        canvas.rotate(sweep,50,50);
        p.setStyle(Paint.Style.FILL);
        canvas.drawCircle(50,7,5,p);
        p.setColor(0xffffffff);
        canvas.drawCircle(50,7,2.4f,p);
        return bitmap;
    }
}

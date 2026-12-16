package dev.dahlia.editor;

import android.graphics.*;
import androidx.core.graphics.PathParser;

/** Original vector decals rendered to transparent bitmaps for both preview and export. */
final class Stickers {
    static final String[] names={"Bloom","Heart","Spark","Arrow","Orbit","Star","Focus","Smile"};
    static Layer make(String name,int pixels){
        Bitmap image=Bitmap.createBitmap(pixels,pixels,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(image);
        c.scale(pixels/100f,pixels/100f);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
        p.setShadowLayer(2,0,1,0x80000000);
        p.setStrokeWidth(5);
        switch(name){
            case "Heart":
                p.setColor(0xffff476a);
                c.drawPath(PathParser.createPathFromPathData("M50 90C42 81 6 61 6 35C6 8 39 4 50 26C63 5 94 9 94 35C94 59 62 79 50 90Z"),p);break;
            case "Spark":
                c.drawPath(PathParser.createPathFromPathData("M39 9Q43 50 74 56Q43 60 39 95Q34 61 5 56Q35 51 39 9ZM76 3Q77 21 95 25Q79 25 76 46Q74 26 57 25Q75 20 76 3Z"),p);break;
            case "Arrow":
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(7);p.setColor(0xffffdb66);
                c.drawPath(PathParser.createPathFromPathData("M10 79Q41 21 89 38M67 13L89 38L58 55"),p);break;
            case "Orbit":
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);c.rotate(-26,50,50);
                c.drawCircle(50,50,29,p);c.drawOval(2,40,98,60,p);
                p.setStyle(Paint.Style.FILL);c.drawCircle(80,23,5,p);break;
            case "Star":
                p.setColor(0xffffd471);
                c.drawPath(PathParser.createPathFromPathData("M50 4L63 33L95 37L71 59L78 91L50 75L22 91L29 59L5 37L37 33Z"),p);break;
            case "Focus":
                p.setStyle(Paint.Style.STROKE);
                c.drawPath(PathParser.createPathFromPathData("M10 30V10H30M70 10H90V30M90 70V90H70M30 90H10V70M38 50H62M50 38V62"),p);break;
            case "Smile":
                p.setColor(0xffffd65d);c.drawCircle(50,50,44,p);p.clearShadowLayer();p.setColor(Color.BLACK);
                c.drawOval(31,26,40,48,p);c.drawOval(60,26,69,48,p);p.setStyle(Paint.Style.STROKE);
                c.drawArc(22,24,78,77,15,150,false,p);break;
            default:
                Path petal=PathParser.createPathFromPathData("M50 44Q37 24 50 4Q61 25 50 44Z");
                for(int i=0;i<16;i++){c.drawPath(petal,p);c.rotate(22.5f,50,50);}
        }
        Layer layer=new Layer(image);
        layer.size=.24f;layer.x=.77f;layer.y=.24f;
        return layer;
    }
}

package dev.dahlia.editor;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import java.io.IOException;

final class Photos {
    static Bitmap read(Context context,Uri uri,int limit)throws IOException{
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(),uri),
            (decoder,info,source)->{
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                float ratio=Math.min(1f,limit/(float)Math.max(w,h));
                decoder.setTargetSize(Math.max(1,Math.round(w*ratio)),Math.max(1,Math.round(h*ratio)));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
    }
}

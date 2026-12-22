package it.mdovideo.skip;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.SystemClock;
import android.view.Display;
import android.view.accessibility.AccessibilityWindowInfo;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

final class VisionEngine {
    private final SkipService service;
    private final SharedMdoAi shared;
    private String previousLabel="";
    private final TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private boolean busy,closed;
    private int generation;
    private Rect previous;
    private int previousWindow=-1;
    private long previousAt;
    private String lastStatus="";
    VisionEngine(SkipService service){this.service=service;shared=new SharedMdoAi(service);}
    void reset(){generation++;previous=null;previousWindow=-1;previousLabel="";shared.reset();}
    void close(){closed=true;reset();shared.close();recognizer.close();}
    private void report(String text){if(!text.equals(lastStatus)){lastStatus=text;Diagnostics.add(service,"AI Vision | "+text);}}
    private Rect windowBounds(int id){
        java.util.List<AccessibilityWindowInfo> windows=service.getWindows();
        Rect found=null;
        try{
            for(AccessibilityWindowInfo w:windows){
                if(w.getId()==id&&w.getType()==AccessibilityWindowInfo.TYPE_APPLICATION){
                    Rect b=new Rect();w.getBoundsInScreen(b);found=b;break;
                }
            }
        }finally{for(AccessibilityWindowInfo w:windows)w.recycle();}
        // Caller independently verifies active YouTube root and window ID.
        return found;
    }
    void capture(int id,boolean adHint,Rect playerHint){
        if(Build.VERSION.SDK_INT<30||busy||closed||!service.visionStillAllowed(id))return;
        Rect bounds=windowBounds(id);
        if(bounds==null||bounds.isEmpty()){report("Finestra YouTube non disponibile");return;}
        busy=true;final int epoch=generation;
        final int token=Build.VERSION.SDK_INT<34?service.beginLegacyCurtainCapture():0;
        AccessibilityService.TakeScreenshotCallback callback=new AccessibilityService.TakeScreenshotCallback(){
            @Override public void onFailure(int code){
                service.endLegacyCurtainCapture(token);
                busy=false;if(closed||epoch!=generation)return;
                previous=null;report("Schermata non disponibile (codice "+code+")");
            }
            @Override public void onSuccess(AccessibilityService.ScreenshotResult result){
                service.endLegacyCurtainCapture(token);
                HardwareBuffer buffer=result.getHardwareBuffer();
                Bitmap hardware=null,copy=null;
                try{
                    if(closed||epoch!=generation||!service.visionStillAllowed(id)){busy=false;return;}
                    Rect current=windowBounds(id);
                    if(current==null||!current.equals(bounds)){busy=false;reset();return;}
                    hardware=Bitmap.wrapHardwareBuffer(buffer,result.getColorSpace());
                    if(hardware==null){busy=false;report("Immagine non disponibile");return;}
                    boolean windowCapture=Build.VERSION.SDK_INT>=34;
                    if(windowCapture){
                        if(Math.abs(hardware.getWidth()-bounds.width())>2||Math.abs(hardware.getHeight()-bounds.height())>2){
                            busy=false;report("Dimensioni finestra non coerenti");return;
                        }
                        copy=hardware.copy(Bitmap.Config.ARGB_8888,false);
                    }else{
                        Rect crop=new Rect(bounds);
                        if(!crop.intersect(0,0,hardware.getWidth(),hardware.getHeight())||!crop.equals(bounds)){busy=false;report("Finestra parzialmente visibile");return;}
                        Bitmap software=hardware.copy(Bitmap.Config.ARGB_8888,false);
                        if(software==null){busy=false;return;}
                        if(crop.left==0&&crop.top==0&&crop.width()==software.getWidth()&&crop.height()==software.getHeight())copy=software;
                        else{copy=Bitmap.createBitmap(software,crop.left,crop.top,crop.width(),crop.height());if(copy!=software)software.recycle();}
                    }
                    if(copy==null){busy=false;return;}
                    Rect area=new Rect(bounds);
                    if(playerHint!=null){
                        Rect crop=new Rect(playerHint);
                        if(crop.intersect(bounds)&&crop.width()>0&&crop.height()>0)area=crop;
                    }
                    Rect relative=new Rect(area);relative.offset(-bounds.left,-bounds.top);
                    if(relative.left!=0||relative.top!=0||relative.width()!=copy.getWidth()||relative.height()!=copy.getHeight()){
                        Bitmap cropped=Bitmap.createBitmap(copy,relative.left,relative.top,relative.width(),relative.height());
                        if(cropped!=copy){copy.recycle();copy=cropped;}
                    }
                    final Rect origin=new Rect(area);
                    Bitmap image=copy;
                    recognizer.process(InputImage.fromBitmap(image,0))
                      .addOnSuccessListener(service.getMainExecutor(),text->{
                          if(!closed&&epoch==generation&&service.visionStillAllowed(id))analyze(text,id,origin,bounds,image.getWidth(),image.getHeight(),adHint);
                      })
                      .addOnFailureListener(service.getMainExecutor(),e->{if(!closed&&epoch==generation)report("Errore riconoscimento locale: "+e.getClass().getSimpleName());})
                      .addOnCompleteListener(service.getMainExecutor(),task->{image.recycle();busy=false;});
                    copy=null;
                }catch(RuntimeException e){busy=false;report("Impossibile elaborare schermata");}
                finally{if(copy!=null)copy.recycle();if(hardware!=null)hardware.recycle();buffer.close();}
            }
        };
        Runnable request=()->{
            if(closed||epoch!=generation||!service.visionStillAllowed(id)){service.endLegacyCurtainCapture(token);busy=false;return;}
            try{
                if(Build.VERSION.SDK_INT>=34)service.takeScreenshotOfWindow(id,service.getMainExecutor(),callback);
                else service.takeScreenshot(Display.DEFAULT_DISPLAY,service.getMainExecutor(),callback);
            }catch(RuntimeException e){service.endLegacyCurtainCapture(token);busy=false;report("Permesso schermata non disponibile");}
        };
        if(token!=0)new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(request,120);
        else request.run();
    }
    private void analyze(Text result,int id,Rect origin,Rect window,int width,int height,boolean adHint){
        Rect button=null,ambiguous=null;String candidateLabel="",ambiguousLabel="";int candidates=0,ambiguousCount=0;boolean ad=false;
        for(Text.TextBlock block:result.getTextBlocks()){
            for(Text.Line line:block.getLines()){
                String t=SkipService.label(line.getText());Rect box=line.getBoundingBox();
                if(SkipService.adText(t)||SkipService.fullSkip(t))ad=true;
                if(box==null||box.isEmpty())continue;
                boolean exact=SkipService.shortSkip(t)||SkipService.fullSkip(t);
                if(box.width()>width*0.60||box.height()>height*0.24||box.centerY()<height*0.025)continue;
                if(exact){button=new Rect(box);candidateLabel=t;candidates++;}
                else if(SharedMdoAi.eligible(t)){ambiguous=new Rect(box);ambiguousLabel=t;ambiguousCount++;}
            }
        }
        // AI may confirm only one bounded OCR candidate in a separately confirmed ad.
        // Exact OCR never waits for the model. A fresh second OCR image is still required.
        if(candidates==0&&ambiguousCount==1&&ambiguous!=null&&(ad||adHint)&&shared.confirms(ambiguousLabel)){
            button=ambiguous;candidateLabel=ambiguousLabel;candidates=1;
        }
        boolean overlay=false;
        if(candidates==1&&button!=null&&(candidateLabel.equals("salta")||candidateLabel.equals("skip"))){
            Rect absolute=new Rect(button);
            absolute.offset(origin.left,origin.top);
            overlay=service.visualOverlay(id,absolute);
        }
        if(!(ad||adHint||overlay)||candidates!=1||button==null){previous=null;report(candidates>1?"Più pulsanti possibili: nessun tocco":!(ad||adHint)?"Nessun contesto pubblicitario":"Salta non riconosciuto visivamente");return;}
        if(ad)service.visionAdEvidence(id);
        button.offset(origin.left,origin.top);
        long now=SystemClock.elapsedRealtime();
        if(previous==null||!candidateLabel.equals(previousLabel)||previousWindow!=id||now-previousAt>3500||Math.abs(previous.centerX()-button.centerX())>24||Math.abs(previous.centerY()-button.centerY())>24){
            service.visionPreview(id,button);
            previous=new Rect(button);previousLabel=candidateLabel;previousWindow=id;previousAt=now;report("Salta rilevato: verifica seconda immagine");return;
        }
        Rect current=windowBounds(id);
        if(current==null||!current.equals(window)||!service.visionStillAllowed(id)){reset();return;}
        if(service.visionTap(id,button)){report("Tocco Salta inviato tramite OCR");previous=null;}
        else{previous=null;report("Tocco OCR non autorizzato");}
    }
}

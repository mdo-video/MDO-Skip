package it.mdovideo.skip;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shared MDO Fluid modal surface for app-owned dialogs. */
final class FluidDialog {
    private final Activity host;
    private final Dialog dialog;
    private final LinearLayout content,actions;
    private final TextView message;
    private final int surface,outline,ink,muted,accent,onAccent;
    private ProgressBar progress;
    private Runnable cancelAction;
    private boolean shown;
    FluidDialog(Activity host,String eyebrow,String title,String body){
        this.host=host;
        boolean light=(host.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)!=Configuration.UI_MODE_NIGHT_YES;
        surface=light?0xfff8fbfa:0xff1b2528;outline=light?0xffd8e4e0:0xff344447;
        ink=light?0xff172926:0xffe6f4f1;muted=light?0xff526d67:0xffa4bbb7;
        accent=light?0xff087c6a:0xff67d9c1;onAccent=light?Color.WHITE:0xff102b24;
        dialog=new Dialog(host);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(host);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);
        content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);
        content.setBackground(shape(surface,outline,26));content.setPadding(dp(24),dp(24),dp(24),dp(22));
        scroll.addView(content);dialog.setContentView(scroll);
        TextView kicker=text(eyebrow,11,accent,true);kicker.setLetterSpacing(.10f);add(content,kicker,0);
        add(content,text(title,24,ink,true),9);
        message=text(body,15,muted,false);message.setLineSpacing(dp(3),1f);add(content,message,10);
        actions=new LinearLayout(host);actions.setOrientation(LinearLayout.VERTICAL);
        add(content,actions,20);
        dialog.setOnCancelListener(d->{if(cancelAction!=null)cancelAction.run();});
    }
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int border,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;
    }
    private TextView text(String value,int sp,int color,boolean bold){
        TextView t=new TextView(host);t.setText(value);t.setTextSize(sp);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;
    }
    private void add(LinearLayout parent,View view,int top){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);parent.addView(view,lp);
    }
    FluidDialog action(String label,boolean primary,Runnable task){
        Button b=new Button(host);b.setAllCaps(false);b.setText(label);b.setTextSize(15);
        b.setTextColor(primary?onAccent:ink);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));
        b.setPadding(dp(12),dp(10),dp(12),dp(10));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22088877),shape(primary?accent:surface,primary?0:outline,18),null));
        b.setOnClickListener(v->{dismiss();if(task!=null)task.run();});
        add(actions,b,actions.getChildCount()==0?0:8);return this;
    }
    FluidDialog cancelAction(Runnable task){cancelAction=task;return this;}
    FluidDialog nonCancelable(){dialog.setCancelable(false);dialog.setCanceledOnTouchOutside(false);return this;}
    FluidDialog withProgress(){
        progress=new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);progress.setMax(100);
        progress.setProgressTintList(ColorStateList.valueOf(accent));
        progress.setIndeterminateTintList(ColorStateList.valueOf(accent));
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(outline));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(8));lp.topMargin=dp(20);
        content.addView(progress,content.indexOfChild(actions),lp);actions.setVisibility(View.GONE);return this;
    }
    void progress(int percent,String label){
        if(!shown||!dialog.isShowing())return;
        message.setText(label);
        if(progress!=null){progress.setIndeterminate(percent<0);if(percent>=0)progress.setProgress(Math.min(100,percent));}
    }
    void show(){
        if(host.isFinishing()||host.isDestroyed())return;
        dialog.show();shown=true;
        Window w=dialog.getWindow();if(w==null)return;
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.58f);
        int width=host.getResources().getConfiguration().screenWidthDp;
        int height=host.getResources().getConfiguration().screenHeightDp;
        int maxWidth=dp(Math.min(440,Math.max(240,width-40)));
        int maxHeight=dp(Math.max(160,height-48));
        w.setGravity(Gravity.CENTER);w.setLayout(maxWidth,-2);
        // Keep long logs scrollable in landscape without stretching the modal.
        View decor=w.getDecorView();decor.measure(View.MeasureSpec.makeMeasureSpec(maxWidth,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(maxHeight,View.MeasureSpec.AT_MOST));
        w.setLayout(maxWidth,Math.min(maxHeight,Math.max(dp(120),decor.getMeasuredHeight())));
    }
    void dismiss(){if(shown&&dialog.isShowing())dialog.dismiss();shown=false;}
}

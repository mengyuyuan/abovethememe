package com.abovethememe.client.gui;

/** Stable columns and input bounds for the floating words. */
record InkLayout(int mid,int top,int height,int half,int gap) {
    static InkLayout fit(int screenWidth,int screenHeight,boolean inspect) {
        int half=Math.min(inspect?326:268,(screenWidth-56)/2);
        int h=Math.min(284,screenHeight-54);
        int centreGap=inspect ? Math.min(Math.max(25,screenWidth/9),Math.max(0,half-129)) : 0;
        return new InkLayout(screenWidth/2,(screenHeight-h)/2-5,h,half,centreGap);
    }

    int x(int page) { return page==0 ? mid-half+12 : mid+gap+12; }
    int width() { return half-gap-24; }
    int bottom() { return top+height; }
    int body() { return top+42; }
    int footer() { return bottom()-24; }
    int navY() { return top+7; }
    int nav(int i,int n) { return mid+(2*i+1-n)*Math.min(56,(half*2-50)/n)/2; }
    int filterX(int i) { return mid+(i-2)*Math.min(48,(half*2-20)/5); }
    int indexWidth() { return Math.max(74,Math.min(124,half*3/5)); }
    int columnX() { return x(0)+indexWidth()+22; }
    int columnWidth() { return mid+half-12-columnX(); }
    int indexY(int i) { return body()+23+i*Math.min(27,(footer()-body()-43)/3); }
    int draftWidth() { return Math.min(316,half*2-40); }
    int draftX() { return mid-draftWidth()/2; }
    int draftHeight() { return Math.max(48,Math.min(96,height/3)); }
    int rows(int spacing) { return Math.max(1,(footer()-body()-3)/spacing); }

    /** A strike must stay on its original entry and pass most of its text, in either direction. */
    record Strike(int entry,int x,int y,int w,int h) {
        boolean contains(double px,double py) { return px>=x && px<=x+w && py>=y && py<=y+h; }
        boolean done(int current,double startX,double startY,double endX,double endY) {
            return entry==current && contains(startX,startY) && Math.abs(endY-y-h*.5)<=h*.5+6
                    && (startX<=x+w*.32 && endX>=x+w*.72 || startX>=x+w*.68 && endX<=x+w*.28)
                    && Math.abs(endX-startX)>=w*.55;
        }
    }
}

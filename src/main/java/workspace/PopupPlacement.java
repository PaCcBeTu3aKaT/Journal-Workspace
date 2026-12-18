package workspace;

/** Fit an expandable selector in the visible scene. No neighbour is resized by this geometry. */
record PopupPlacement(double x,double y,double width,double height,boolean above) {
    static PopupPlacement fit(double viewWidth,double viewHeight,double left,double top,double anchorWidth,double anchorHeight,
                              double desiredWidth,double desiredHeight,boolean preferAbove){
        final double margin=4;
        if(viewWidth<=2*margin||viewHeight<=2*margin||anchorWidth<=0||anchorHeight<=0
                ||left+anchorWidth<=0||left>=viewWidth||top+anchorHeight<=0||top>=viewHeight)return null;
        double bottom=top+anchorHeight;
        double roomTop=Math.max(0,top-margin),roomBottom=Math.max(0,viewHeight-bottom-margin);
        boolean above=preferAbove?(roomTop>=Math.min(50,desiredHeight)||roomTop>=roomBottom)
                :(roomBottom<desiredHeight&&roomTop>roomBottom);
        double height=Math.min(desiredHeight,above?roomTop:roomBottom);
        if(height<24)return null; // let a native popup handle very tight window edges
        double width=Math.min(viewWidth-2*margin,Math.max(anchorWidth,desiredWidth));
        double x=Math.clamp(left,margin,viewWidth-margin-width);
        double y=above?top-height:bottom;
        return new PopupPlacement(x,y,width,height,above);
    }
}

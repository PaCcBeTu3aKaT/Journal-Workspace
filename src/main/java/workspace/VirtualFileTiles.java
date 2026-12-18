package workspace;

import javafx.geometry.Bounds;
import javafx.geometry.BoundingBox;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.TilePane;
import java.util.*;
import java.util.function.Function;

/** Continuous fixed-size grid. Only visible rows and a one-row overscan own scene nodes. */
final class VirtualFileTiles<T> extends TilePane {
    private List<T> items = List.of();
    private Function<T, Node> factory;
    private final Map<Integer, Node> live = new LinkedHashMap<>();
    private ScrollPane scroll;
    private int pinned = -1;
    private boolean refreshing;
    private Object configuration;
    VirtualFileTiles(){sceneProperty().addListener((o,a,b)->{if(b==null)releaseNodes();else requestLayout();});}
    private static void dispose(Node node){Object ticket=node.getProperties().remove("orbita.presentation");if(ticket instanceof FilePresentation.Ticket t)t.close();}
    private void releaseNodes(){live.values().forEach(VirtualFileTiles::dispose);live.clear();getChildren().clear();}
    void clear(){setItems(List.of(),null,null);}

    void attach(ScrollPane pane) {
        scroll = pane;
        pane.viewportBoundsProperty().addListener((o, a, b) -> requestLayout());
        pane.vvalueProperty().addListener((o, a, b) -> requestLayout());
    }

    void setItems(List<T> values, Function<T, Node> creator) { setItems(values,creator,null); }
    void setItems(List<T> values, Function<T, Node> creator,Object key) {
        Map<T,Node> previous=new HashMap<>();
        if(key!=null&&Objects.equals(key,configuration)&&pinned<0){for(var entry:live.entrySet())previous.put(items.get(entry.getKey()),entry.getValue());}
        else releaseNodes();
        items = List.copyOf(values);
        factory = creator;
        configuration=key;
        pinned = -1;
        live.clear();
        if(!previous.isEmpty()){for(int i=0;i<items.size();i++){Node node=previous.remove(items.get(i));if(node!=null)live.put(i,node);}previous.values().forEach(VirtualFileTiles::dispose);}
        getChildren().removeIf(n->!live.containsValue(n));
        requestLayout();
        refresh();
    }

    private double tw() { return Math.max(1, getPrefTileWidth()); }
    private double th() { return Math.max(1, getPrefTileHeight()); }
    private double availableWidth() {
        double width = getWidth();
        if (width <= 0 && scroll != null) width = scroll.getViewportBounds().getWidth();
        return width > 0 ? width : tw();
    }
    private int columns(double width) {
        Insets in = getInsets();
        return Math.max(1, (int) Math.floor((width - in.getLeft() - in.getRight() + getHgap()) / (tw() + getHgap())));
    }
    private double fullHeight(double width) {
        Insets in = getInsets();
        long rows = (items.size() + (long) columns(width) - 1) / columns(width);
        return in.getTop() + in.getBottom() + rows * th() + Math.max(0, rows - 1) * getVgap();
    }
    @Override protected double computeMinWidth(double height) { return 0; }
    @Override protected double computePrefWidth(double height) { return tw() * 4 + getHgap() * 3 + getInsets().getLeft() + getInsets().getRight(); }
    @Override protected double computeMinHeight(double width) { return computePrefHeight(width); }
    @Override protected double computePrefHeight(double width) { return fullHeight(width > 0 ? width : availableWidth()); }
    @Override protected double computeMaxHeight(double width) { return computePrefHeight(width); }

    private double viewportHeight() {
        double h = scroll == null ? 0 : scroll.getViewportBounds().getHeight();
        return h > 0 ? h : 480;
    }
    private double offset(double width) {
        if (scroll == null) return 0;
        double range = scroll.getVmax() - scroll.getVmin();
        return range <= 0 ? 0 : (scroll.getVvalue() - scroll.getVmin()) / range * Math.max(0, fullHeight(width) - viewportHeight());
    }
    Bounds itemBounds(int index) {
        int cols = columns(availableWidth());
        return new BoundingBox(getInsets().getLeft() + (index % cols) * (tw() + getHgap()),
                getInsets().getTop() + (index / cols) * (th() + getVgap()), tw(), th());
    }
    void intersecting(Bounds b,java.util.function.IntConsumer visit){
        int cols=columns(availableWidth());double step=th()+getVgap();int first=Math.max(0,(int)Math.floor((b.getMinY()-getInsets().getTop())/step));int last=Math.min((items.size()+cols-1)/cols-1,(int)Math.floor((b.getMaxY()-getInsets().getTop())/step));
        for(int row=first;row<=last;row++)for(int col=0;col<cols;col++){int i=row*cols+col;if(i<items.size()&&b.intersects(itemBounds(i)))visit.accept(i);}
    }
    void reveal(int index) {
        if (index < 0 || index >= items.size()) return;
        double width = availableWidth(), y = itemBounds(index).getMinY(), top = offset(width), h = viewportHeight();
        double target = y < top ? y : y + th() > top + h ? y + th() - h : top;
        double max = Math.max(0, fullHeight(width) - h);
        if (scroll != null && max > 0) scroll.setVvalue(scroll.getVmin() + Math.clamp(target / max, 0, 1) * (scroll.getVmax() - scroll.getVmin()));
        refresh();
    }
    void pin(int index) { pinned = index; refresh(); }
    void unpin() { pinned = -1; requestLayout(); }
    int liveCount() { return live.size(); }
    Map<Integer,Node> visibleNodes(){return Map.copyOf(live);}
    @Override protected void layoutChildren() { refresh(); }
    private void refresh() {
        if (refreshing || factory == null) return;
        refreshing = true;
        try {
            double width = availableWidth(), step = th() + getVgap();
            int cols = columns(width);
            int first = Math.max(0, (int) Math.floor((offset(width) - getInsets().getTop()) / step) - 1) * cols;
            int end = Math.min(items.size(), ((int) Math.ceil((offset(width) + viewportHeight() - getInsets().getTop()) / step) + 1) * cols);
            // Small directories keep all nodes to avoid unnecessary churn and preserve keyboard traversal.
            if (items.size() <= 32) { first = 0; end = items.size(); }
            Set<Integer> wanted = new LinkedHashSet<>();
            for (int i = first; i < end; i++) wanted.add(i);
            if (pinned >= 0 && pinned < items.size()) wanted.add(pinned);
            for(var it=live.entrySet().iterator();it.hasNext();){var entry=it.next();if(!wanted.contains(entry.getKey())){dispose(entry.getValue());it.remove();}}
            List<Node> nodes = new ArrayList<>(wanted.size());
            for (int index : wanted) nodes.add(live.computeIfAbsent(index, i -> factory.apply(items.get(i))));
            if (!getChildren().equals(nodes)) {
                getChildren().removeIf(n -> !nodes.contains(n));
                for(int i=0;i<nodes.size();i++){Node n=nodes.get(i);if(!getChildren().contains(n))getChildren().add(Math.min(i,getChildren().size()),n);}
            }
            for (int index : wanted) {
                Bounds b = itemBounds(index);
                Node node = live.get(index);
                node.resizeRelocate(b.getMinX(), b.getMinY(), b.getWidth(), b.getHeight());
            }
        } finally { refreshing = false; }
    }
}

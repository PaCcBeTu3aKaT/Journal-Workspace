package workspace;

import javafx.scene.Node;
import javafx.scene.Parent;

/** Geometry shared by scene controls and detached popup windows. Font size is logical pixels. */
enum UiDensity {
    COMPACT("Компактная","density-compact",.89),
    STANDARD("Стандартная","density-standard",1),
    SPACIOUS("Просторная","density-spacious",1.18);

    final String label,css;
    final double factor;
    UiDensity(String label,String css,double factor){this.label=label;this.css=css;this.factor=factor;}
    static UiDensity of(String label){for(var value:values())if(value.label.equals(label))return value;return STANDARD;}
    static UiDensity from(Node node){
        for(Node n=node;n!=null;n=n.getParent())for(var value:values())if(n.getStyleClass().contains(value.css))return value;
        return STANDARD;
    }
    void apply(Parent node){
        for(var value:values())if(value!=this)node.getStyleClass().remove(value.css);
        if(!node.getStyleClass().contains(css))node.getStyleClass().add(css);
    }
    double controlHeight(double fontSize){return Math.max(28,Math.round(36*fontSize/14*factor));}
    double popupRow(double fontSize){return Math.max(28,Math.ceil(36*fontSize/14*factor));}
}

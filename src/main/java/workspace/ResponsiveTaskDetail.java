package workspace;

import javafx.geometry.Insets;
import javafx.scene.layout.*;

/** One content model, narrow stacked layout and wide two-column layout. */
final class ResponsiveTaskDetail extends VBox {
    private final VBox body, attachments;
    private final HBox columns=new HBox(24);
    private boolean wide;
    ResponsiveTaskDetail(VBox body,VBox attachments){
        super(18);this.body=body;this.attachments=attachments;
        setId("task-detail-responsive");setPadding(new Insets(12,16,12,16));setMinWidth(0);
        body.setMinWidth(0);attachments.setMinWidth(0);
        getChildren().addAll(body,attachments);
        widthProperty().addListener((o,a,b)->arrange(b.doubleValue()>=880));
    }
    private void arrange(boolean next){
        if(next==wide)return;wide=next;getChildren().clear();columns.getChildren().clear();
        if(wide){body.setPrefWidth(530);attachments.setPrefWidth(330);HBox.setHgrow(body,Priority.ALWAYS);HBox.setHgrow(attachments,Priority.ALWAYS);columns.getChildren().addAll(body,attachments);getChildren().add(columns);}
        else{body.setPrefWidth(USE_COMPUTED_SIZE);attachments.setPrefWidth(USE_COMPUTED_SIZE);getChildren().addAll(body,attachments);}
    }
    boolean wide(){return wide;}
}

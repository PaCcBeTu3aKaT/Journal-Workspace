package workspace;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Keep the same live list, tree and editor when the workspace gets narrower.
 * Wide: three resizable panes. Medium: list or categories beside editor.
 * Narrow: one useful pane at a time, accessible through the same controls. */
final class ResponsiveNotes extends StackPane {
    private final SplitPane split=new SplitPane();
    private final VBox categories,list,editor;
    private final StackPane left=new StackPane(),single=new StackPane();
    private final Button showCategories=button("Категории","folder"),backToList=button("К списку","chevron-left"),
            showEditor=button("Редактор","file-text"),backToNotes=button("К списку заметок","chevron-left");
    private final HBox editorHeader=new HBox(6,backToNotes);
    private final VBox editorHost;
    private final double[] wideDividers;
    private int mode=-1;
    private double twoDivider=.37;
    private boolean pickingCategory,editing,arranging,focusedMode;
    private final Button exitFocus=button("Вернуть панели","panel-left");
    void toggleFocus(){focusedMode=!focusedMode;arrange(getWidth());}

    ResponsiveNotes(TreeView<?> tree,VBox list,VBox editor,double[] dividers,FlowPane toolbar, ListView<?> selection){
        this.list=list;this.editor=editor;this.wideDividers=dividers;
        setId("notes-responsive");setMinSize(0,0);
        split.getStyleClass().add("file-split");split.setMinSize(0,0);
        categories=new VBox(6,backToList,tree);categories.setMinSize(135,0);VBox.setVgrow(tree,Priority.ALWAYS);
        tree.setMinSize(0,0);list.setMinSize(172,0);editor.setMinSize(0,0);
        editorHeader.getChildren().add(exitFocus);exitFocus.setOnAction(e->toggleFocus());exitFocus.setId("notes-exit-focus");editorHeader.setAlignment(Pos.CENTER_LEFT);editorHost=new VBox(5,editorHeader,editor);editorHost.setMinSize(250,0);VBox.setVgrow(editor,Priority.ALWAYS);
        toolbar.getChildren().addFirst(showCategories);toolbar.getChildren().add(showEditor);
        showCategories.setId("note-categories-toggle");backToList.setId("note-categories-back");
        showEditor.setId("note-editor-show");backToNotes.setId("note-editor-back");
        showCategories.setOnAction(e->{pickingCategory=true;editing=false;updateVisibility();});
        backToList.setOnAction(e->{pickingCategory=false;editing=false;updateVisibility();});
        showEditor.setOnAction(e->{editing=true;updateVisibility();});
        backToNotes.setOnAction(e->{editing=false;updateVisibility();});
        tree.getSelectionModel().selectedItemProperty().addListener((o,a,b)->{if(b!=null&&pickingCategory){pickingCategory=false;editing=false;updateVisibility();}});
        selection.getSelectionModel().selectedItemProperty().addListener((o,a,b)->{if(b!=null){editing=true;pickingCategory=false;updateVisibility();}});
        widthProperty().addListener((o,a,b)->arrange(b.doubleValue()));
        arrange(1000);
    }
    private static Button button(String text,String icon){
        Button b=UiLanguage.localized(new Button("",Icons.icon(icon,16)),text);b.setTooltip(UiLanguage.tooltip(text));
        return b;
    }
    private static void visible(Node n,boolean value){n.setVisible(value);n.setManaged(value);}
    private void updateVisibility(){
        if(mode<0)return;
        visible(exitFocus,focusedMode);if(focusedMode){visible(editorHeader,true);visible(backToNotes,false);visible(editorHost,true);return;}visible(backToNotes,mode==0);
        visible(showCategories,mode!=2);visible(backToList,mode!=2);
        visible(showEditor,mode==0);visible(editorHeader,mode==0);
        visible(categories,mode==2||pickingCategory);
        visible(list,mode==2||!pickingCategory&&(mode==1||!editing));
        visible(left,mode!=0||!editing||pickingCategory);
        visible(editorHost,mode!=0||editing&&!pickingCategory);
    }
    private void arrange(double width){
        if(width<=0)return;
        // Allow both side panes real space before restoring the original three-pane layout.
        int next=focusedMode?3:width>=760?2:width>=460?1:0;
        if(next==mode||arranging)return;
        arranging=true;
        var scene=getScene();Node focused=scene==null?null:scene.getFocusOwner();
        try{
            if(mode==2&&split.getDividers().size()==2){var positions=split.getDividerPositions();wideDividers[0]=positions[0];wideDividers[1]=positions[1];}
            if(mode==1&&split.getDividers().size()==1)twoDivider=split.getDividerPositions()[0];
            MorphSurface.closeAll(scene);
            getChildren().clear();split.getItems().clear();left.getChildren().clear();single.getChildren().clear();
            mode=next;
            if(next==3){getChildren().setAll(editorHost);}
            else if(next==2){split.getItems().setAll(categories,list,editorHost);split.setDividerPositions(wideDividers);for(int i=0;i<split.getDividers().size();i++){final int index=i;split.getDividers().get(i).positionProperty().addListener((o,a,b)->{if(mode==2&&!arranging)wideDividers[index]=b.doubleValue();});}getChildren().setAll(split);}
            else{
                left.getChildren().setAll(list,categories);left.setMinSize(172,0);
                if(next==1){split.getItems().setAll(left,editorHost);split.setDividerPositions(twoDivider);getChildren().setAll(split);}
                else{single.getChildren().setAll(left,editorHost);getChildren().setAll(single);}
            }
            updateVisibility();
        }finally{arranging=false;}
        if(focused!=null)Platform.runLater(()->{if(focused.getScene()==getScene()&&focused.isVisible()&&getScene()!=null&&getScene().getFocusOwner()!=focused)focused.requestFocus();});
    }
}

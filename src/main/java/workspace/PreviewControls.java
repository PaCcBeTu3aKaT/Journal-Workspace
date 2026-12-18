package workspace;

import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.geometry.Pos;
import javafx.scene.image.ImageView;
import javafx.print.PrinterJob;
import javafx.scene.Node;

/** Common navigation and zoom controls for document and image viewers. */
final class PreviewControls {
    static Button icon(String role,String text,Runnable command){Button b=new Button("",Icons.icon(role,17));b.setAccessibleText(text);b.setTooltip(UiLanguage.tooltip(text));b.setOnAction(e->command.run());return b;}
    static Button button(String text,Runnable command){Button b=UiLanguage.localized(new Button(),text);b.setOnAction(e->command.run());return b;}
    static HBox zoom(ImageViewport viewport){Label percent=new Label("Вписать");Runnable update=()->percent.setText(viewport.percent()+"%");Button minus=icon("zoom-out","Уменьшить",()->{viewport.zoom(1/1.2);update.run();}),plus=icon("zoom-in","Увеличить",()->{viewport.zoom(1.2);update.run();});HBox bar=new HBox(6,minus,percent,plus,icon("maximize","Вписать в окно",()->{viewport.fit();update.run();}),button("1:1",()->{viewport.actual();update.run();}),icon("rotate-ccw","Повернуть влево",()->{viewport.rotate(-1);update.run();}),icon("rotate-cw","Повернуть вправо",()->{viewport.rotate(1);update.run();}));bar.setAlignment(Pos.CENTER_LEFT);viewport.viewportBoundsProperty().addListener((o,a,b)->update.run());viewport.addEventHandler(javafx.scene.input.ScrollEvent.SCROLL,e->{if(e.isControlDown())update.run();});return bar;}
    static void print(ImageViewport viewport,Node owner){if(viewport.image()==null)return;PrinterJob job=PrinterJob.createPrinterJob();if(job==null){new Alert(Alert.AlertType.WARNING,"Принтеры недоступны").show();return;}if(!job.showPrintDialog(owner.getScene().getWindow())){job.cancelJob();return;}var layout=job.getJobSettings().getPageLayout();ImageView image=new ImageView(viewport.image());image.setPreserveRatio(true);image.setFitWidth(layout.getPrintableWidth());image.setFitHeight(layout.getPrintableHeight());if(job.printPage(image))job.endJob();else job.cancelJob();}
}

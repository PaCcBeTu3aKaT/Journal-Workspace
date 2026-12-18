package workspace;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
/** Workspace-scoped mutations. No irreversible deletion fallback. */
final class FileOperations {
    private FileOperations() {}
    @FunctionalInterface interface TrashBackend { boolean move(Path p) throws IOException; }
    record Result(List<Path> completed,List<Path> failed,List<String> errors) {
        String message(){return "Обработано: "+completed.size()+", ошибок: "+failed.size()+(errors.isEmpty()?"":"\n"+String.join("\n",errors));}
    }
    static boolean protectedPath(Path root,Path path){
        Path r=root.toAbsolutePath().normalize(), p=path.toAbsolutePath().normalize();
        return !p.startsWith(r)||p.equals(r)||p.startsWith(r.resolve(".journal"));
    }
    private static Path checked(Path root,Path path,boolean allowRoot)throws IOException{
        Path p=path.toAbsolutePath().normalize();
        if((!allowRoot||!p.equals(root))&&protectedPath(root,p))throw new IOException("Служебный путь или путь вне рабочей среды");
        if(!p.startsWith(root)||Files.isSymbolicLink(p)||!p.toRealPath().startsWith(root.toRealPath()))throw new IOException("Небезопасный путь");
        Path cursor=root;for(Path part:root.relativize(p)){cursor=cursor.resolve(part);if(Files.isSymbolicLink(cursor))throw new IOException("Символическая ссылка");}
        return p;
    }
    static Result transfer(WorkspaceStore store,Path destination,List<Path> items,boolean move)throws IOException{
        return transfer(store,destination,items,move,null);
    }
    static Result transfer(WorkspaceStore store,Path destination,List<Path> items,boolean move,OperationHistory history)throws IOException{
        return transfer(store,destination,items,move,history,()->false,n->{});
    }
    static Result transfer(WorkspaceStore store,Path destination,List<Path> items,boolean move,OperationHistory history,java.util.function.BooleanSupplier cancel,java.util.function.IntConsumer progress)throws IOException{
        Path dir=checked(store.root,destination,true);
        if(!Files.isDirectory(dir))throw new IOException("Папка назначения недоступна");
        return each(items,p->{Path from=checked(store.root,p,false);if(dir.startsWith(from))throw new IOException("Нельзя поместить папку в саму себя");
            if(move&&from.getParent().equals(dir))return;
            Path dst=Disk.unique(dir,from.getFileName().toString());
            if(move){Files.move(from,dst);store.moved(from,dst);if(history!=null)history.moved(from,dst);}else {Disk.copy(from,dst);if(history!=null)history.created(dst);}
        },cancel,progress);
    }
    static Result trash(WorkspaceStore store,List<Path> items,TrashBackend backend){
        return each(items,p->{Path from=checked(store.root,p,false);if(!backend.move(from))throw new IOException("Системная корзина отклонила операцию");store.removed(from);});
    }
    @FunctionalInterface private interface Operation {void run(Path p)throws IOException;}
    private static Result each(List<Path> items,Operation op){return each(items,op,()->false,n->{});}
    private static Result each(List<Path> items,Operation op,java.util.function.BooleanSupplier cancel,java.util.function.IntConsumer progress){
        List<Path> completed=new ArrayList<>(),failed=new ArrayList<>();List<String> errors=new ArrayList<>();
        for(Path p:items){if(cancel.getAsBoolean()){failed.add(p);errors.add(p.getFileName()+": операция остановлена пользователем");continue;}try{op.run(p);completed.add(p);}catch(IOException|RuntimeException e){failed.add(p);errors.add(p.getFileName()+": "+Objects.toString(e.getMessage(),e.getClass().getSimpleName()));}progress.accept(completed.size()+failed.size());}
        return new Result(List.copyOf(completed),List.copyOf(failed),List.copyOf(errors));
    }
}

package workspace;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/** Local Git, without an external executable or implicit publishing. */
final class LocalGit implements AutoCloseable {
    record Change(String path,String kind) { public String toString(){return kind+" - "+path;} }
    record Commit(String id,String author,String date,String message) { public String toString(){return id.substring(0,8)+" - "+message+" - "+author+" - "+date;} }
    private final Git git;
    private LocalGit(Git git){this.git=git;}
    static LocalGit open(Path folder)throws IOException {
        if(!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS)||!Files.isDirectory(folder.resolve(".git"),LinkOption.NOFOLLOW_LINKS))throw new IOException("Выберите корневую папку локального Git-репозитория");
        return new LocalGit(Git.open(folder.toFile()));
    }
    static LocalGit init(Path folder)throws Exception {
        if(!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS)||Files.isSymbolicLink(folder)||Files.exists(folder.resolve(".git"),LinkOption.NOFOLLOW_LINKS))throw new IOException("Папка недоступна или Git уже подключён");
        for(Path parent=folder.getParent();parent!=null;parent=parent.getParent())if(Files.exists(parent.resolve(".git"),LinkOption.NOFOLLOW_LINKS))throw new IOException("Папка уже входит в другой репозиторий");
        return new LocalGit(Git.init().setDirectory(folder.toFile()).setInitialBranch("main").call());
    }
    List<Change> changes()throws Exception {
        var status=git.status().call();var paths=new TreeMap<String,String>();
        status.getUntracked().forEach(p->paths.put(p,"Новый"));status.getAdded().forEach(p->paths.put(p,"Добавлен в индекс"));status.getChanged().forEach(p->paths.put(p,"В индексе"));status.getModified().forEach(p->paths.put(p,"Изменён"));status.getMissing().forEach(p->paths.put(p,"Удалён"));status.getRemoved().forEach(p->paths.put(p,"Удалён"));status.getConflicting().forEach(p->paths.put(p,"Конфликт"));
        return paths.entrySet().stream().map(e->new Change(e.getKey(),e.getValue())).toList();
    }
    Commit commit(List<String> selected,String message,String name,String email)throws Exception {
        if(selected.isEmpty()||message.isBlank()||name.isBlank()||email.isBlank())throw new IOException("Выберите файлы, заполните описание и автора");
        var status=git.status().call();if(!status.getConflicting().isEmpty())throw new IOException("Сначала разрешите конфликты Git");
        Set<String> staged=new HashSet<>(status.getAdded());staged.addAll(status.getChanged());staged.addAll(status.getRemoved());
        if(!selected.containsAll(staged))throw new IOException("В индексе уже есть другие файлы. Выберите их или завершите операцию внешним Git-клиентом");
        Set<String> available=new HashSet<>();for(var c:changes())available.add(c.path());
        Path root=git.getRepository().getWorkTree().toPath();
        for(String path:selected){if(!available.contains(path)||!gitAllowed(path))throw new IOException("Недопустимый или служебный файл: "+path);Path target=root.resolve(path).normalize();if(!target.startsWith(root))throw new IOException("Путь вне репозитория");for(Path parent=target;parent!=null&&parent.startsWith(root);parent=parent.getParent())if(Files.isSymbolicLink(parent))throw new IOException("Символическая ссылка");}
        for(String path:new LinkedHashSet<>(selected)){if(Files.exists(root.resolve(path),LinkOption.NOFOLLOW_LINKS))git.add().addFilepattern(path).call();else git.add().setUpdate(true).addFilepattern(path).call();}
        return info(git.commit().setMessage(message.strip()).setAuthor(name,email).setCommitter(name,email).call());
    }
    private static boolean gitAllowed(String path){return SyncPaths.allowed(path)||path.equals(".gitignore")||path.equals(".gitattributes");}
    List<Commit> history()throws Exception {
        if(git.getRepository().resolve("HEAD")==null)return List.of();var result=new ArrayList<Commit>();for(var c:git.log().setMaxCount(200).call())result.add(info(c));return List.copyOf(result);
    }
    String commitDiff(String id)throws IOException {
        if(id==null||!id.matches("[0-9a-f]{40}"))throw new IOException("Некорректный ID коммита");
        var repo=git.getRepository();
        try(var walk=new org.eclipse.jgit.revwalk.RevWalk(repo);
            var bytes=new java.io.ByteArrayOutputStream();
            var diff=new org.eclipse.jgit.diff.DiffFormatter(new java.io.OutputStream(){
                @Override public void write(int b)throws IOException{if(bytes.size()>=1024*1024)throw new IOException("Изменения коммита больше 1 МиБ");bytes.write(b);}
                @Override public void write(byte[] b,int off,int len)throws IOException{if(len>1024*1024-bytes.size())throw new IOException("Изменения коммита больше 1 МиБ");bytes.write(b,off,len);}
            })){
            var commit=walk.parseCommit(org.eclipse.jgit.lib.ObjectId.fromString(id));
            if(commit.getParentCount()>1)throw new IOException("Сравнение merge-коммита требует выбора родителя");
            diff.setRepository(repo);diff.setBinaryFileThreshold(512*1024);
            var oldTree=commit.getParentCount()==0?null:walk.parseCommit(commit.getParent(0)).getTree();
            diff.format(oldTree,commit.getTree());diff.flush();
            return bytes.toString(java.nio.charset.StandardCharsets.UTF_8);
        }
    }
    Commit revertLast(String id,String name,String email)throws Exception{
        if(name.isBlank()||email.isBlank())throw new IOException("Укажите автора");
        var repo=git.getRepository();var head=repo.resolve("HEAD");
        if(head==null||!head.name().equals(id)||!git.status().call().isClean()||repo.getFullBranch()==null||!repo.getFullBranch().startsWith("refs/heads/")||repo.getRepositoryState()!=org.eclipse.jgit.lib.RepositoryState.SAFE)throw new IOException("Отмена доступна только для последнего коммита чистой ветки");
        try(var walk=new org.eclipse.jgit.revwalk.RevWalk(repo)){
            var commit=walk.parseCommit(head);
            if(commit.getParentCount()!=1)throw new IOException("Нельзя отменить начальный или merge-коммит");
        }
        var config=repo.getConfig();
        String previousName=config.getString("user",null,"name"),previousEmail=config.getString("user",null,"email");
        RevCommit result;
        try{
            config.setString("user",null,"name",name);config.setString("user",null,"email",email);
            result=git.revert().include(head).call();
        }finally{
            if(previousName==null)config.unset("user",null,"name");else config.setString("user",null,"name",previousName);
            if(previousEmail==null)config.unset("user",null,"email");else config.setString("user",null,"email",previousEmail);
        }
        if(result==null)throw new IOException("Git не смог завершить отмену. Проверьте состояние репозитория.");
        return info(result);
    }
    List<String> branches()throws Exception{return git.branchList().call().stream().map(r->Repository.shortenRefName(r.getName())).toList();}
    String branch()throws IOException{return git.getRepository().getBranch();}
    void createBranch(String name)throws Exception{git.branchCreate().setName(name).call();}
    void checkout(String name)throws Exception{if(!git.status().call().isClean())throw new IOException("Сначала сохраните или уберите незакоммиченные изменения");git.checkout().setName(name).call();}
    record Remote(String name,String url) { @Override public String toString(){return name+" — "+url;} }
    private static boolean githubUrl(String value){
        try{
            var uri=java.net.URI.create(value);
            return "https".equals(uri.getScheme())&&"github.com".equalsIgnoreCase(uri.getHost())
                &&uri.getPort()==-1&&uri.getUserInfo()==null&&uri.getQuery()==null&&uri.getFragment()==null
                &&uri.getRawPath()!=null&&uri.getRawPath().matches("/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")
                &&!Arrays.asList(uri.getPath().split("/")).contains("..");
        }catch(IllegalArgumentException e){return false;}
    }
    private static boolean validRemote(String url,Path workTree){
        if(githubUrl(url))return true;
        try{
            Path p=Path.of(url);
            // Local bare repositories are useful for offline projects and reproducible tests.
            return p.isAbsolute()&&Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS)
                &&Files.isRegularFile(p.resolve("HEAD"),LinkOption.NOFOLLOW_LINKS)
                &&Files.isDirectory(p.resolve("objects"),LinkOption.NOFOLLOW_LINKS)
                &&!p.normalize().startsWith(workTree.toAbsolutePath().normalize());
        }catch(RuntimeException e){return false;}
    }
    List<Remote> remotes()throws IOException {
        var config=git.getRepository().getConfig();var result=new ArrayList<Remote>();
        for(String name:config.getSubsections("remote")){
            if(!name.matches("[A-Za-z0-9_-]+"))continue;
            String[] urls=config.getStringList("remote",name,"url");
            if(urls.length==1&&validRemote(urls[0],git.getRepository().getWorkTree().toPath()))result.add(new Remote(name,urls[0]));
        }
        result.sort(Comparator.comparing(Remote::name));
        return List.copyOf(result);
    }
    private String checkedRemote(Remote remote,String branch)throws IOException{
        if(!remotes().contains(remote))throw new IOException("Адрес удалённого репозитория изменился или не поддерживается");
        if(branch==null||branch.isBlank()||!Repository.isValidRefName("refs/heads/"+branch))
            throw new IOException("Недопустимое имя ветки");
        var cfg=git.getRepository().getConfig();
        // Do not allow URL rewrites to silently change the explicitly selected destination.
        if(!cfg.getSubsections("url").isEmpty())throw new IOException("Git URL rewrite не поддерживается этой командой");
        if(cfg.getSubsections("remote").contains(remote.url()))throw new IOException("Адрес совпадает с именем другого remote");
        return "refs/remotes/"+remote.name()+"/"+branch;
    }
    String fetchBranch(Remote remote,String branch)throws Exception{
        String ref=checkedRemote(remote,branch);
        var monitor=new org.eclipse.jgit.lib.ProgressMonitor(){
            public void start(int total){}
            public void beginTask(String title,int total){}
            public void update(int completed){}
            public void endTask(){}
            public boolean isCancelled(){return Thread.currentThread().isInterrupted();}
            public void showDuration(boolean enabled){}
        };
        // Explicit URL and refspec: never fetch into a local branch or use remote-configured refspecs.
        var result=git.fetch().setRemote(remote.url()).setRefSpecs("+refs/heads/"+branch+":"+ref)
            .setTagOpt(org.eclipse.jgit.transport.TagOpt.NO_TAGS).setTimeout(25)
            .setCredentialsProvider(null).setCheckFetchedObjects(true).setProgressMonitor(monitor)
            .setRecurseSubmodules(org.eclipse.jgit.lib.SubmoduleConfig.FetchRecurseSubmodulesMode.NO).call();
        var advertised=result.getAdvertisedRef("refs/heads/"+branch);
        var resolved=git.getRepository().resolve(ref);
        if(advertised==null||resolved==null||!resolved.equals(advertised.getObjectId()))
            throw new IOException("Ветка не получена");
        return resolved.name();
    }
    String pullFastForward(Remote remote,String branch)throws Exception{
        var repo=git.getRepository();
        if(repo.getFullBranch()==null||!repo.getFullBranch().equals("refs/heads/"+branch)
            ||repo.getRepositoryState()!=org.eclipse.jgit.lib.RepositoryState.SAFE||!git.status().call().isClean())
            throw new IOException("Pull доступен только на выбранной чистой локальной ветке");
        var head=repo.resolve("HEAD");if(head==null)throw new IOException("Локальная ветка не имеет коммитов");
        String fetched=fetchBranch(remote,branch);
        if(!head.equals(repo.resolve("HEAD"))||!git.status().call().isClean())throw new IOException("Локальная ветка изменилась во время Fetch");
        var target=org.eclipse.jgit.lib.ObjectId.fromString(fetched);
        try(var walk=new org.eclipse.jgit.revwalk.RevWalk(repo)){
            if(!walk.isMergedInto(walk.parseCommit(head),walk.parseCommit(target)))
                throw new IOException("Ветки разошлись или локальная ветка опережает удалённую. Изменения не объединены.");
        }
        // A clean status can still contain ignored files. Refuse an incoming tracked path
        // that would replace one, and refuse traversal through existing symlink parents.
        Path work=repo.getWorkTree().toPath().toAbsolutePath().normalize();
        var index=repo.readDirCache();
        try(var walk=new org.eclipse.jgit.revwalk.RevWalk(repo);
            var tree=new org.eclipse.jgit.treewalk.TreeWalk(repo)){
            tree.addTree(walk.parseCommit(target).getTree());tree.setRecursive(true);
            while(tree.next()){
                if(Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException("Pull отменён");
                String name=tree.getPathString();Path path=work.resolve(name).normalize();
                if(!path.startsWith(work)||name.equals(".journal")||name.startsWith(".journal/"))throw new IOException("Недопустимый входящий путь Git");
                for(Path parent=path.getParent();parent!=null&&parent.startsWith(work);parent=parent.getParent()){
                    if(Files.isSymbolicLink(parent))throw new IOException("Входящий путь проходит через символическую ссылку");
                }
                if(index.getEntry(name)==null&&Files.exists(path,LinkOption.NOFOLLOW_LINKS))
                    throw new IOException("Входящий файл конфликтует с существующим локальным файлом: "+name);
            }
        }
        var result=git.merge().include(target).setFastForward(org.eclipse.jgit.api.MergeCommand.FastForwardMode.FF_ONLY).call();
        if(!result.getMergeStatus().isSuccessful())throw new IOException("Fast-forward Pull не выполнен");
        return fetched;
    }

    private static org.eclipse.jgit.lib.ProgressMonitor cancellationMonitor(){
        return new org.eclipse.jgit.lib.ProgressMonitor(){
            public void start(int total){}
            public void beginTask(String title,int total){}
            public void update(int completed){}
            public void endTask(){}
            public boolean isCancelled(){return Thread.currentThread().isInterrupted();}
            public void showDuration(boolean enabled){}
        };
    }
    /** Clone into a new directory only. Inspect the selected tree before checkout. */
    static void cloneInto(String url,String branch,Path destination)throws Exception{
        Path target=destination.toAbsolutePath().normalize(),parent=target.getParent();
        if(parent==null||!Files.isDirectory(parent,LinkOption.NOFOLLOW_LINKS)
            ||Files.exists(target,LinkOption.NOFOLLOW_LINKS)||!validRemote(url,target)
            ||branch==null||branch.isBlank()||!Repository.isValidRefName("refs/heads/"+branch))
            throw new IOException("Недопустимый адрес, ветка или папка назначения уже существует");
        for(Path p=parent;p!=null;p=p.getParent())
            if(Files.isSymbolicLink(p)||Files.exists(p.resolve(".git"),LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Нельзя клонировать через ссылку или внутрь существующего проекта");
        var global=org.eclipse.jgit.util.SystemReader.getInstance().getUserConfig();
        if(!global.getSubsections("url").isEmpty()||!global.getSubsections("filter").isEmpty())
            throw new IOException("Clone: глобальные URL rewrite и внешние фильтры требуют отдельной проверки");
        Path staging=Files.createTempDirectory(parent,".orbita-clone-");
        try{
            String ref="refs/heads/"+branch;
            try(Git copy=Git.cloneRepository().setURI(url).setDirectory(staging.toFile()).setBranch(ref)
                    .setBranchesToClone(List.of(ref)).setCloneAllBranches(false).setCloneSubmodules(false)
                    .setNoTags().setNoCheckout(true).setTimeout(25).setCredentialsProvider(null)
                    .setProgressMonitor(cancellationMonitor()).call()){
                var repo=copy.getRepository();var id=repo.resolve(ref);
                if(id==null)throw new IOException("Ветка не найдена");
                try(var walk=new org.eclipse.jgit.revwalk.RevWalk(repo);
                    var tree=new org.eclipse.jgit.treewalk.TreeWalk(repo)){
                    tree.addTree(walk.parseCommit(id).getTree());tree.setRecursive(true);
                    var names=new ArrayList<String>();
                    while(tree.next()){
                        if(Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException("Clone отменён");
                        String name=tree.getPathString();
                        var mode=tree.getFileMode(0);
                        // Conservative portable subset; ordinary hidden project files are permitted.
                        if(mode!=org.eclipse.jgit.lib.FileMode.REGULAR_FILE&&mode!=org.eclipse.jgit.lib.FileMode.EXECUTABLE_FILE)
                            throw new IOException("Clone: символические ссылки и подмодули пока не поддерживаются");
                        if(!clonePathAllowed(name))throw new IOException("Недопустимый путь Git: "+name);
                        if(names.size()>=100_000)throw new IOException("Clone: больше 100000 файлов");
                        names.add(name);
                    }
                    SyncPaths.checkCollisions(names);
                }
                copy.checkout().setName(branch).call();
                if(!copy.status().call().isClean())throw new IOException("Копия репозитория не готова");
            }
            if(Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException("Clone отменён");
            // Do not use REPLACE_EXISTING or ATOMIC_MOVE (whose replacement semantics vary).
            Files.move(staging,target);
        }finally{
            if(Files.exists(staging,LinkOption.NOFOLLOW_LINKS))PreviewProcess.removeTree(staging);
        }
    }
    private static boolean clonePathAllowed(String name){
        if(name==null||name.isBlank()||name.length()>2048||name.startsWith("/")||name.contains("\\"))return false;
        for(String part:name.split("/",-1)){
            String lower=part.toLowerCase(Locale.ROOT);
            if(part.isBlank()||part.equals(".")||part.equals("..")||lower.equals(".git")||lower.equals(".journal")
                ||part.endsWith(" ")||part.endsWith(".")||part.matches(".*[<>:\"|?*\\p{Cntrl}].*")
                ||lower.matches("(con|prn|aux|nul|com[1-9¹²³]|lpt[1-9¹²³])(?:\\..*)?"))return false;
        }
        return true;
    }
    record PushPlan(Remote remote,String branch,String expectedRemote,String head,List<Commit> commits){}
    private void checkLocalPush(Remote remote,String branch)throws IOException{
        checkedRemote(remote,branch);
        if(githubUrl(remote.url()))throw new IOException("Push на GitHub требует отдельной проверки авторизации и разрешений");
        var repo=git.getRepository();
        if(!("refs/heads/"+branch).equals(repo.getFullBranch())||repo.getRepositoryState()!=org.eclipse.jgit.lib.RepositoryState.SAFE)
            throw new IOException("Выберите текущую локальную ветку");
        var cfg=repo.getConfig();
        // An explicit URL, not a configured pushurl or mirror. Reject executable hook/config overrides.
        if(cfg.getString("core",null,"hooksPath")!=null)throw new IOException("Нестандартные Git hooks не поддерживаются");
        if(Files.exists(repo.getDirectory().toPath().resolve("hooks/pre-push"),LinkOption.NOFOLLOW_LINKS))throw new IOException("Push с внешним pre-push hook не поддерживается");
    }
    PushPlan preparePush(Remote remote,String branch)throws Exception{
        checkLocalPush(remote,branch);
        if(!git.status().call().isClean())throw new IOException("Сначала сохраните локальные изменения");
        var repo=git.getRepository();var head=repo.resolve("HEAD");
        if(head==null)throw new IOException("Локальная ветка не имеет коммитов");
        // Restrict initial implementation to existing destination branches.
        String remoteId=fetchBranch(remote,branch);
        if(!head.equals(repo.resolve("HEAD"))||!git.status().call().isClean())
            throw new IOException("Локальная ветка изменилась во время проверки");
        var target=org.eclipse.jgit.lib.ObjectId.fromString(remoteId);
        List<Commit> commits=new ArrayList<>();
        try(var walk=new org.eclipse.jgit.revwalk.RevWalk(repo)){
            if(!walk.isMergedInto(walk.parseCommit(target),walk.parseCommit(head)))
                throw new IOException("Удалённая ветка опережает локальную или ветки разошлись");
            walk.reset();walk.markStart(walk.parseCommit(head));walk.markUninteresting(walk.parseCommit(target));
            for(var commit:walk){
                if(Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException("Проверка отменена");
                if(commits.size()>=100)throw new IOException("Более 100 исходящих коммитов — отправка не разрешена");
                try(var tree=new org.eclipse.jgit.treewalk.TreeWalk(repo)){
                    tree.addTree(commit.getTree());tree.setRecursive(true);
                    while(tree.next()){
                        if(Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException("Проверка отменена");
                        String name=tree.getPathString();
                        // Same exclusions as local commit; also reject symlinks/submodules.
                        if(!gitAllowed(name)||!clonePathAllowed(name)
                            ||(tree.getFileMode(0)!=org.eclipse.jgit.lib.FileMode.REGULAR_FILE
                               &&tree.getFileMode(0)!=org.eclipse.jgit.lib.FileMode.EXECUTABLE_FILE))
                            throw new IOException("Исходящая история содержит служебный или неподдерживаемый путь: "+name);
                    }
                }
                commits.add(info(commit));
            }
        }
        if(commits.isEmpty())throw new IOException("Нет новых коммитов для отправки");
        return new PushPlan(remote,branch,remoteId,head.name(),List.copyOf(commits));
    }
    String pushReviewed(PushPlan plan)throws Exception{
        // Rebuild the plan after the user's confirmation. Refuse any changes.
        if(!preparePush(plan.remote(),plan.branch()).equals(plan))
            throw new IOException("Локальная или удалённая ветка изменилась; проверьте состав повторно");
        String ref="refs/heads/"+plan.branch();
        // Exact reviewed source commit and expected previous target. Never force.
        var results=git.push().setRemote(plan.remote().url())
            .setRefSpecs(new org.eclipse.jgit.transport.RefSpec(plan.head()+":"+ref))
            .setRefLeaseSpecs(new org.eclipse.jgit.transport.RefLeaseSpec(ref,plan.expectedRemote()))
            .setForce(false).setTimeout(25).setCredentialsProvider(null)
            .setProgressMonitor(cancellationMonitor()).call();
        boolean confirmed=false;
        for(var result:results){
            var update=result.getRemoteUpdate(ref);
            if(update==null||!update.getNewObjectId().name().equals(plan.head())
                ||(update.getStatus()!=org.eclipse.jgit.transport.RemoteRefUpdate.Status.OK
                   &&update.getStatus()!=org.eclipse.jgit.transport.RemoteRefUpdate.Status.UP_TO_DATE))
                throw new IOException("Push не подтверждён: "+(update==null?"нет ответа":update.getStatus()));
            confirmed=true;
        }
        if(!confirmed)throw new IOException("Push не подтверждён");
        return plan.head();
    }
    private static Commit info(RevCommit c){return new Commit(c.name(),c.getAuthorIdent().getName(),Instant.ofEpochSecond(c.getCommitTime()).toString(),c.getFullMessage());}
    @Override public void close(){git.close();}
}

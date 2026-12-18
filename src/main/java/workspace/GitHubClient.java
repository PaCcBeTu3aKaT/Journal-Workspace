package workspace;

import com.fasterxml.jackson.databind.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;

/** Read-only GitHub REST API client. Never runs git or mutates a remote repository. */
final class GitHubClient implements AutoCloseable {
    record Repo(String owner,String name) {
        Repo {if(!valid(owner)||!valid(name))throw new IllegalArgumentException("Неверное имя репозитория");}
        private static boolean valid(String s){return s!=null&&s.matches("[A-Za-z0-9._-]{1,100}")&&!s.equals(".")&&!s.equals("..");}
        @Override public String toString(){return owner+"/"+name;}
        static Repo parse(String input){String s=input.strip();if(s.startsWith("https://")){URI u=URI.create(s);if(!"github.com".equalsIgnoreCase(u.getHost())||u.getUserInfo()!=null||u.getPort()!=-1||u.getQuery()!=null||u.getFragment()!=null)throw new IllegalArgumentException("Укажите HTTPS-ссылку на репозиторий github.com");s=u.getPath().replaceFirst("^/","");}s=s.replaceFirst("/$","").replaceFirst("\\.git$","");String[] p=s.split("/",-1);if(p.length!=2)throw new IllegalArgumentException("Укажите owner/repository или ссылку на GitHub");return new Repo(p[0],p[1]);}
    }
    record Info(Repo repo,String defaultBranch,String description){}
    record Entry(String name,String path,String type,long size){boolean directory(){return type.equals("dir");}boolean file(){return type.equals("file");}}
    private static final long FILE_LIMIT=100L*1024*1024, ZIP_LIMIT=512L*1024*1024;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final ObjectMapper json=new ObjectMapper();private final URI api;private volatile String token; private volatile long session; private volatile GitHubDeviceAuth oauth;private volatile long oauthEpoch;
    private final Map<String, Cached> cache=new LinkedHashMap<>(32,.75f,true);
    private record Cached(long at,JsonNode value){}
    record Asset(long id,String name,long size){}
    record Release(String tag,String name,String body,List<Asset> assets){}
    boolean authenticated(){return !token.isEmpty()&&(oauth==null||GitHubSessionStore.matches(oauthEpoch));}
    long session(){return session;}
    synchronized void setToken(String value){oauth=null;token=value==null?"":value.strip();session++;cache.clear();}
    synchronized void useOAuth(GitHubDeviceAuth auth,GitHubDeviceAuth.Session value){long bound=GitHubSessionStore.bind(value);setToken(value.access());oauthEpoch=bound;oauth=auth;}
    synchronized void clearCache(){cache.clear();}
    GitHubClient(){this(URI.create("https://api.github.com"),System.getenv("JW_GITHUB_TOKEN"));}
    /** Package-private endpoint injection for local deterministic tests. */
    GitHubClient(URI api,String token){this.api=api;this.token=token==null?"":token.strip();}
    private static String enc(String s){return URLEncoder.encode(s,StandardCharsets.UTF_8).replace("+","%20");}
    private static String segments(String path){if(path==null||path.isEmpty())return "";StringJoiner out=new StringJoiner("/");for(String x:path.split("/",-1)){if(x.isEmpty()||x.equals(".")||x.equals("..")||x.contains("\\")||x.chars().anyMatch(Character::isISOControl))throw new IllegalArgumentException("Некорректный путь в репозитории");out.add(enc(x));}return out.toString();}
    private URI endpoint(Repo repo,String suffix){return URI.create(api.toString()+"/repos/"+enc(repo.owner())+"/"+enc(repo.name())+suffix);}
    private String ref(String ref){return ref==null||ref.isBlank()?"":"?ref="+enc(ref);}
    private HttpResponse<InputStream> request(URI url,String accept)throws IOException,InterruptedException{
        return request(url,accept,true);
    }
    private HttpResponse<InputStream> request(URI url,String accept,boolean authenticatedRequest)throws IOException,InterruptedException{
        URI here=url;for(int redirect=0;redirect<4;redirect++){
            boolean onApi=Objects.equals(here.getHost(),api.getHost())&&here.getPort()==api.getPort()&&Objects.equals(here.getScheme(),api.getScheme());
            if(!onApi&&(!"https".equals(here.getScheme())||here.getUserInfo()!=null||here.getPort()!=-1||!Set.of("codeload.github.com","raw.githubusercontent.com","objects.githubusercontent.com","release-assets.githubusercontent.com").contains(here.getHost())))throw new IOException("GitHub перенаправил запрос на неподдерживаемый адрес");
            HttpRequest.Builder b=HttpRequest.newBuilder(here).timeout(Duration.ofSeconds(30)).header("User-Agent","JournalWorkspace/0.5").header("Accept",accept).GET();
            if(onApi){b.header("X-GitHub-Api-Version","2022-11-28");String credential=authenticatedRequest?token:"";GitHubDeviceAuth auth=authenticatedRequest?oauth:null;if(auth!=null){try{credential=GitHubSessionStore.fresh(auth,oauthEpoch).access();}catch(InterruptedException e){throw e;}catch(Exception e){throw new IOException("GitHub: необходимо повторно войти в аккаунт",e);}}if(!credential.isEmpty())b.header("Authorization","Bearer "+credential);}
            var r=http.send(b.build(),HttpResponse.BodyHandlers.ofInputStream());int status=r.statusCode();
            if(Set.of(301,302,303,307,308).contains(status)){try(var ignored=r.body()){here=here.resolve(r.headers().firstValue("location").orElseThrow(()->new IOException("Пустое перенаправление GitHub")));}continue;}
            if(authenticatedRequest && onApi && (status==403||status==404) && here.getPath().startsWith(api.getPath()+"/repos/")){try(var ignored=r.body()){}return request(url,accept,false);}
            if(status<200||status>=300){try(var ignored=r.body()){throw new IOException(switch(status){case 401->"GitHub: недействительный токен";case 403,429->"GitHub: доступ ограничен или исчерпан лимит запросов";case 404->"GitHub: репозиторий или файл не найден либо нет доступа";default->"GitHub: HTTP "+status;});}}
            return r;
        }throw new IOException("Слишком много перенаправлений GitHub");
    }
    private JsonNode getJson(URI u)throws IOException,InterruptedException{
        if(oauth!=null&&!GitHubSessionStore.matches(oauthEpoch))throw new IOException("Аккаунт GitHub изменился");String key=u.toString();long generation=session;boolean reusable=key.contains("/contents")||key.contains("/branches?")||key.contains("/tags?")||key.contains("/releases?");
        if(reusable)synchronized(this){var c=cache.get(key);if(c!=null&&System.nanoTime()-c.at()<15_000_000_000L)return c.value();}
        var r=request(u,"application/vnd.github+json");try(var in=r.body()){byte[] bytes=in.readNBytes(8*1024*1024+1);if(bytes.length>8*1024*1024)throw new IOException("Ответ GitHub слишком большой");JsonNode result=json.readTree(bytes);if(reusable&&bytes.length<=256*1024)synchronized(this){if(generation==session){cache.put(key,new Cached(System.nanoTime(),result));while(cache.size()>24)cache.remove(cache.keySet().iterator().next());}}return result;}
    }
    record Profile(String login,String name,String avatar){}
    Profile profile()throws IOException,InterruptedException{if(!authenticated())throw new IOException("Войдите через GitHub");var n=getJson(URI.create(api+"/user"));String login=n.path("login").asText();if(login.isBlank())throw new IOException("Не удалось определить аккаунт");return new Profile(login,n.path("name").asText(""),n.path("avatar_url").asText(""));}
    List<Info> starred()throws IOException,InterruptedException{List<Info> result=new ArrayList<>();for(int i=1;i<=10;i++){var n=getJson(URI.create(api+"/user/starred?per_page=100&page="+i));result.addAll(infos(n));if(n.size()<100)break;}return List.copyOf(result);}
    String account()throws IOException,InterruptedException{if(!authenticated())throw new IOException("Подключите токен GitHub");String login=getJson(URI.create(api+"/user")).path("login").asText("");if(login.isBlank())throw new IOException("Не удалось определить аккаунт");return login;}
    List<Info> ownRepositories()throws IOException,InterruptedException{if(!authenticated())throw new IOException("Подключите токен GitHub");List<Info> result=new ArrayList<>();for(int page=1;page<=10;page++){JsonNode n=getJson(URI.create(api+"/user/repos?per_page=100&sort=updated&page="+page));result.addAll(infos(n));if(n.size()<100)break;}return List.copyOf(result);}
    List<Info> installedRepositories()throws IOException,InterruptedException{Map<Repo,Info> out=new LinkedHashMap<>();for(int page=1;page<=10;page++){var installs=getJson(URI.create(api+"/user/installations?per_page=100&page="+page)).path("installations");for(var install:installs){long id=install.path("id").asLong();if(id<=0)continue;for(int n=1;n<=10;n++){var repos=getJson(URI.create(api+"/user/installations/"+id+"/repositories?per_page=100&page="+n)).path("repositories");for(Info r:infos(repos))out.put(r.repo(),r);if(repos.size()<100)break;}}if(installs.size()<100)break;}return List.copyOf(out.values());}
    record RepositoryList(List<Info> entries,String warning){}
    /** Public repositories need no installation; private ones are scoped to installed repositories. */
    RepositoryList accountRepositories(String login)throws IOException,InterruptedException{
        if(!Repo.valid(login))throw new IOException("Некорректное имя аккаунта");
        long generation=session;Map<String,Info> out=new LinkedHashMap<>();List<String> warnings=new ArrayList<>();
        try{for(int page=1;page<=10;page++){
            var response=request(URI.create(api+"/users/"+enc(login)+"/repos?type=owner&per_page=100&sort=updated&page="+page),"application/vnd.github+json",false);
            JsonNode n;try(var in=response.body()){byte[] bytes=in.readNBytes(8*1024*1024+1);if(bytes.length>8*1024*1024)throw new IOException("Ответ GitHub слишком большой");n=json.readTree(bytes);}
            for(var info:infos(n))out.put(info.repo().toString().toLowerCase(Locale.ROOT),info);if(n.size()<100)break;
        }}catch(IOException e){warnings.add("Публичные репозитории: "+e.getMessage());}
        try{for(var info:oauth!=null?installedRepositories():ownRepositories())out.put(info.repo().toString().toLowerCase(Locale.ROOT),info);}catch(IOException e){warnings.add("Разрешённые репозитории: "+e.getMessage());}
        if(generation!=session||(oauth!=null&&!GitHubSessionStore.matches(oauthEpoch)))throw new IOException("Аккаунт GitHub изменился");
        return new RepositoryList(List.copyOf(out.values()),String.join("\n",warnings));
    }
    List<Info> search(String q)throws IOException,InterruptedException{return infos(getJson(URI.create(api+"/search/repositories?per_page=50&q="+enc(q))).path("items"));}
    private List<Info> infos(JsonNode n)throws IOException{if(!n.isArray())throw new IOException("Некорректный список репозиториев");List<Info> result=new ArrayList<>();for(var v:n){try{Repo r=Repo.parse(v.path("full_name").asText());result.add(new Info(r,v.path("default_branch").asText("main"),v.path("description").asText("")));}catch(IllegalArgumentException ignored){}}return List.copyOf(result);}
    List<Release> releases(Repo r)throws IOException,InterruptedException{JsonNode n=getJson(endpoint(r,"/releases?per_page=50"));if(!n.isArray())throw new IOException("Некорректный список релизов");List<Release> out=new ArrayList<>();for(var v:n){List<Asset> assets=new ArrayList<>();for(var a:v.path("assets")){long id=a.path("id").asLong();String name=a.path("name").asText();if(id>0&&!name.isBlank())assets.add(new Asset(id,name,a.path("size").asLong()));}out.add(new Release(v.path("tag_name").asText(),v.path("name").asText(),v.path("body").asText(""),List.copyOf(assets)));}return List.copyOf(out);}
    Path asset(Repo r,Asset a,Path root,Path dir)throws IOException,InterruptedException{if(a.id()<=0||a.size()>ZIP_LIMIT)throw new IOException("Релиз превышает лимит 512 МиБ");return save(endpoint(r,"/releases/assets/"+a.id()),"application/octet-stream",a.name(),root,dir,ZIP_LIMIT);}
    Info info(Repo r)throws IOException,InterruptedException{JsonNode n=getJson(endpoint(r,""));String branch=n.path("default_branch").asText("");if(branch.isBlank())throw new IOException("Не удалось определить ветку репозитория");return new Info(r,branch,n.path("description").asText(""));}
    List<String> branches(Repo r)throws IOException,InterruptedException{return names(r,"branches");}
    List<String> tags(Repo r)throws IOException,InterruptedException{return names(r,"tags");}
    private List<String> names(Repo r,String endpoint)throws IOException,InterruptedException{List<String> out=new ArrayList<>();for(int page=1;page<=10;page++){JsonNode n=getJson(endpoint(r,"/"+endpoint+"?per_page=100&page="+page));if(!n.isArray())throw new IOException("Некорректный список GitHub");for(var v:n){String name=v.path("name").asText("");if(!name.isBlank())out.add(name);}if(n.size()<100)break;}return List.copyOf(out);}
    List<Entry> list(Repo r,String branch,String folder)throws IOException,InterruptedException{String path=segments(folder);JsonNode n=getJson(endpoint(r,"/contents"+(path.isEmpty()?"":"/"+path)+ref(branch)));if(!n.isArray())throw new IOException("GitHub: путь не является каталогом");List<Entry> entries=new ArrayList<>();for(JsonNode e:n){String name=e.path("name").asText(""),p=e.path("path").asText(""),type=e.path("type").asText("");if(name.isEmpty()||p.isEmpty()||!Set.of("file","dir","symlink","submodule").contains(type))continue;segments(p);entries.add(new Entry(name,p,type,e.path("size").asLong(0)));}entries.sort(Comparator.comparing(Entry::directory).reversed().thenComparing(Entry::name,String.CASE_INSENSITIVE_ORDER));return List.copyOf(entries);}
    byte[] previewBytes(Repo r,String branch,Entry e,int limit)throws IOException,InterruptedException{if(!e.file()||limit<1||limit>32*1024*1024||e.size()>limit)throw new IOException("Файл превышает лимит предпросмотра");var response=request(endpoint(r,"/contents/"+segments(e.path())+ref(branch)),"application/vnd.github.raw+json");try(var in=response.body()){byte[] bytes=in.readNBytes(limit+1);if(bytes.length>limit)throw new IOException("Файл превышает лимит предпросмотра");return bytes;}}
    String preview(Repo r,String branch,Entry e)throws IOException,InterruptedException{if(!e.file())throw new IOException("Предпросмотр доступен только для файлов");var response=request(endpoint(r,"/contents/"+segments(e.path())+ref(branch)),"application/vnd.github.raw+json");try(var in=response.body()){byte[] b=in.readNBytes(65537);int n=Math.min(b.length,65536);for(int i=0;i<n;i++)if(b[i]==0)throw new IOException("Бинарный файл: скачайте его для просмотра");return new String(b,0,n,StandardCharsets.UTF_8)+(b.length>65536?"\n… (предпросмотр ограничен 64 КиБ)":"");}}
    Path download(Repo r,String branch,Entry e,Path root,Path dir)throws IOException,InterruptedException{if(!e.file()||e.size()>FILE_LIMIT)throw new IOException("Файл недоступен или превышает лимит 100 МиБ");return save(endpoint(r,"/contents/"+segments(e.path())+ref(branch)),"application/vnd.github.raw+json",e.name(),root,dir,FILE_LIMIT);}
    Path archive(Repo r,String branch,Path root,Path dir)throws IOException,InterruptedException{return save(endpoint(r,"/zipball"+(branch==null||branch.isBlank()?"":"/"+enc(branch))),"application/vnd.github+json",r.name()+"-"+Objects.toString(branch,"main")+".zip",root,dir,ZIP_LIMIT);}
    Path directory(Repo r,String branch,Entry entry,Path root,Path dir)throws IOException,InterruptedException{
        if(!entry.directory())throw new IOException("Выберите каталог");Path target=dir.toAbsolutePath().normalize(),base=root.toAbsolutePath().normalize();if(!target.startsWith(base)||!Files.isDirectory(target,LinkOption.NOFOLLOW_LINKS))throw new IOException("Каталог назначения не существует");Disk.directory(base.toFile(),target.toFile());if(target.startsWith(base.resolve(".journal")))throw new IOException("Служебный каталог");
        Path dest=Disk.unique(target,WorkspaceRules.safeName(entry.name())+".zip"),tmp=Files.createTempFile(target,".journal-copy-",".part");long[] bytes={0};int[] count={0};Set<String> seen=new HashSet<>();
        try{try(var zip=new java.util.zip.ZipOutputStream(Files.newOutputStream(tmp))){zipFolder(r,branch,entry.path(),entry.path(),WorkspaceRules.safeName(entry.name()),zip,bytes,count,seen,0);}if(Thread.currentThread().isInterrupted())throw new InterruptedException();Files.move(tmp,dest);return dest;}finally{Files.deleteIfExists(tmp);}
    }
    private void zipFolder(Repo r,String branch,String folder,String origin,String name,java.util.zip.ZipOutputStream zip,long[] bytes,int[] count,Set<String> seen,int depth)throws IOException,InterruptedException{
        if(depth>32||!seen.add(folder)||++count[0]>3000)throw new IOException("Превышен предел каталога GitHub");if(Thread.currentThread().isInterrupted())throw new InterruptedException();zip.putNextEntry(new java.util.zip.ZipEntry(name+"/"));zip.closeEntry();
        List<Entry> entries=list(r,branch,folder);if(entries.size()>=1000)throw new IOException("GitHub ограничивает содержимое каталога 1000 записями; скачайте весь ZIP");
        for(Entry e:entries){if(!e.path().equals(folder+"/"+e.name())||!WorkspaceRules.safeName(e.name()).equals(e.name())||e.name().equals(".journal"))throw new IOException("Небезопасное имя в каталоге");String next=name+"/"+e.name();if(e.directory()){zipFolder(r,branch,e.path(),origin,next,zip,bytes,count,seen,depth+1);continue;}if(!e.file())throw new IOException("Каталог содержит ссылку или подмодуль; скачайте полный архив");if(++count[0]>3000||e.size()>FILE_LIMIT)throw new IOException("Превышен предел файлов");zip.putNextEntry(new java.util.zip.ZipEntry(next));var response=request(endpoint(r,"/contents/"+segments(e.path())+ref(branch)),"application/vnd.github.raw+json");try(var in=response.body()){DownloadCenter.stream(in);byte[] b=new byte[32768];long file=0;for(int n;(n=in.read(b))!=-1;){if(Thread.currentThread().isInterrupted())throw new InterruptedException();if((bytes[0]+=n)>ZIP_LIMIT||(file+=n)>FILE_LIMIT)throw new IOException("Лимит размера архива");zip.write(b,0,n);DownloadCenter.report(bytes[0],-1);}}finally{DownloadCenter.stream(null);}zip.closeEntry();}
    }
    @Override public void close(){setToken("");http.shutdownNow();}
    private Path save(URI u,String accept,String name,Path root,Path dir,long limit)throws IOException,InterruptedException{
        Path base=root.toAbsolutePath().normalize(),target=dir.toAbsolutePath().normalize();if(!target.startsWith(base)||target.startsWith(base.resolve(".journal"))||!Files.isDirectory(target,LinkOption.NOFOLLOW_LINKS)||!target.toRealPath().startsWith(base.toRealPath()))throw new IOException("Папка назначения вне рабочей среды");Path c=base;for(Path p:base.relativize(target)){c=c.resolve(p);if(Files.isSymbolicLink(c))throw new IOException("Символическая ссылка в пути назначения");}
        String safe=WorkspaceRules.safeName(name);if(safe.equals(".journal"))throw new IOException("Служебное имя файла");Path destination=Disk.unique(target,safe);Path tmp=Files.createTempFile(target,".journal-copy-",".part");
        try{var r=request(u,accept);long total=r.headers().firstValueAsLong("Content-Length").orElse(-1);try(var in=r.body();var out=Files.newOutputStream(tmp)){DownloadCenter.stream(in);long length=0;DownloadCenter.report(0,total);byte[] b=new byte[32768];for(int n;(n=in.read(b))>=0;){if(Thread.currentThread().isInterrupted())throw new InterruptedException("Загрузка отменена");if((length+=n)>limit)throw new IOException("Размер загрузки превышает лимит");out.write(b,0,n);DownloadCenter.report(length,total);}}finally{DownloadCenter.stream(null);}if(Thread.currentThread().isInterrupted())throw new InterruptedException();Files.move(tmp,destination);return destination;}finally{Files.deleteIfExists(tmp);}
    }
}

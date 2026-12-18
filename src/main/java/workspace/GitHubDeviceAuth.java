package workspace;

import com.fasterxml.jackson.databind.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

/** GitHub App Device Flow. Only the public client identifier is distributed. */
final class GitHubDeviceAuth {
    static final String CLIENT_ID="Iv23liQFqPmCSbClWhHV";
    static final String INSTALL="https://github.com/apps/journal-workspace-desktop/installations/new";
    record Device(String code,String userCode,URI verification,long expires,int interval) {}
    record Session(String access,String refresh,long expires) { boolean expired(){return expires<=Instant.now().getEpochSecond()+60;} }
    private final URI base; private final ObjectMapper json=new ObjectMapper();
    GitHubDeviceAuth(){this(URI.create("https://github.com"));}
    GitHubDeviceAuth(URI base){this.base=base;}
    private JsonNode post(String path,Map<String,String> params)throws IOException,InterruptedException{
        String body=params.entrySet().stream().map(e->URLEncoder.encode(e.getKey(),StandardCharsets.UTF_8)+"="+URLEncoder.encode(e.getValue(),StandardCharsets.UTF_8)).collect(java.util.stream.Collectors.joining("&"));
        try(HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NEVER).build()){
            var req=HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(25)).header("User-Agent","Journal-Workspace/0.5").header("Accept","application/json").header("Content-Type","application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(body)).build();
            var response=http.send(req,HttpResponse.BodyHandlers.ofInputStream());try(var in=response.body()){byte[] bytes=in.readNBytes(65537);if(bytes.length>65536)throw new IOException("Ответ авторизации слишком большой");if(response.statusCode()!=200){String reason="";try{var data=json.readTree(bytes);String code=data.path("error").asText(data.path("message").asText());if(code.matches("[a-zA-Z_]{1,80}"))reason=" — "+code;}catch(Exception ignored){}String request=response.headers().firstValue("x-github-request-id").filter(v->v.matches("[a-zA-Z0-9:-]{1,80}")).map(v->"; request ID "+v).orElse("");throw new IOException("GitHub OAuth: "+path+": HTTP "+response.statusCode()+reason+request+(response.statusCode()==404?". Проверьте Client ID и Enable Device Flow.":""));}return json.readTree(bytes);}
        }
    }
    Device begin()throws IOException,InterruptedException{var n=post("/login/device/code",Map.of("client_id",CLIENT_ID));String code=n.path("device_code").asText(),user=n.path("user_code").asText();URI uri=URI.create(n.path("verification_uri").asText("https://github.com/login/device"));if(!uri.equals(URI.create("https://github.com/login/device"))||code.isBlank()||user.isBlank())throw new IOException("Некорректный ответ GitHub Device Flow");return new Device(code,user,uri,Instant.now().getEpochSecond()+Math.min(1800,n.path("expires_in").asLong(900)),Math.max(1,n.path("interval").asInt(5)));}
    Session await(Device d)throws IOException,InterruptedException{int wait=d.interval();while(Instant.now().getEpochSecond()<d.expires()){Thread.sleep(wait*1000L);if(Instant.now().getEpochSecond()>=d.expires())break;var n=post("/login/oauth/access_token",Map.of("client_id",CLIENT_ID,"device_code",d.code(),"grant_type","urn:ietf:params:oauth:grant-type:device_code"));String err=n.path("error").asText();switch(err){case "authorization_pending"->{}case "slow_down"->wait+=5;case ""->{return session(n);}default->throw new IOException("GitHub OAuth: "+err);}}throw new IOException("Код авторизации истёк");}
    Session refresh(Session s)throws IOException,InterruptedException{if(s.refresh().isBlank())throw new IOException("Требуется повторный вход");return session(post("/login/oauth/access_token",Map.of("client_id",CLIENT_ID,"grant_type","refresh_token","refresh_token",s.refresh())));}
    private Session session(JsonNode n)throws IOException{String access=n.path("access_token").asText();if(access.isBlank())throw new IOException("GitHub OAuth: "+n.path("error").asText("нет токена"));return new Session(access,n.path("refresh_token").asText(),Instant.now().getEpochSecond()+n.path("expires_in").asLong(28800));}
}

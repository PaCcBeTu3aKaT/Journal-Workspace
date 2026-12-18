package workspace;

/** Runs with the actual application JAR, not the source resource directory. No real login. */
public final class PackagedOAuthProbe {
    public static void main(String[] args) throws Exception {
        var resource=CloudOAuth.class.getResource("/workspace/oauth-desktop.properties");
        if(resource==null||!resource.getProtocol().equals("jar"))throw new AssertionError("Expected OAuth configuration inside JAR");
        for(var provider:CloudOAuth.Provider.values())for(var purpose:CloudOAuth.Purpose.values()){
            var config=CloudOAuth.Config.load(provider,purpose);
            if(!config.configured()&&provider!=CloudOAuth.Provider.GOOGLE)throw new AssertionError("Missing desktop registration: "+provider+" / "+purpose);
            System.out.println((config.configured()?"PASS packaged configuration: ":"PASS explicit private configuration required: ")+provider+" / "+purpose);
        }
        new PackagedOAuthTest().bothProvidersHaveDesktopConfigurationAndGeneratePkceRequests();
        System.out.println("PASS URL and PKCE generation from actual JAR; no live account tested");
    }
}

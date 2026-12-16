package fr.weaccess.terrain;
import com.ale.rainbowsdk.connection.Connection;
import com.ale.infra.rest.listeners.RainbowResult;
import kotlin.Unit;
import kotlin.coroutines.Continuation;

enum Environment {
    SANDBOX("Sandbox", "sandbox.openrainbow.com", ""),
    PRODUCTION("Production","openrainbow.com","");

    final String label,host,defaultId;
    Environment(String label,String host,String defaultId){
        this.label=label;this.host=host;this.defaultId=defaultId;
    }
    boolean pbx(){return this==PRODUCTION;}
    Object connect(Connection api, String email,String password,Continuation<RainbowResult<Unit>> cb) {
        return api.signIn(email,password,host,cb);
    }
}

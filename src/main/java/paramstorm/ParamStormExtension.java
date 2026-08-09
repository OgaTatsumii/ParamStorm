package paramstorm;

import burp.api.montoya.BurpExtension;
import burp.api.montoya.MontoyaApi;

public class ParamStormExtension implements BurpExtension {
    @Override
    public void initialize(MontoyaApi api) {
        api.extension().setName("ParamStorm");
        api.logging().logToOutput("ParamStorm loaded");
    }
}

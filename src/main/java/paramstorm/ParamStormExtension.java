package paramstorm;

import burp.api.montoya.BurpExtension;
import burp.api.montoya.MontoyaApi;
import paramstorm.ui.ParamStormTab;
import paramstorm.ui.SendToContextMenu;

public class ParamStormExtension implements BurpExtension {
    @Override
    public void initialize(MontoyaApi api) {
        api.extension().setName("ParamStorm");

        ParamStormTab tab = new ParamStormTab(api);
        api.userInterface().registerSuiteTab("ParamStorm", tab.uiComponent());
        api.userInterface().registerContextMenuItemsProvider(
                new SendToContextMenu(tab::addRequests));

        api.logging().logToOutput("ParamStorm loaded");
    }
}

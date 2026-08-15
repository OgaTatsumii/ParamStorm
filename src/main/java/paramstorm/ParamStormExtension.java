package paramstorm;

import burp.api.montoya.BurpExtension;
import burp.api.montoya.MontoyaApi;
import paramstorm.ui.ParamStormTab;
import paramstorm.ui.SendToContextMenu;

import javax.swing.SwingUtilities;

public class ParamStormExtension implements BurpExtension {
    @Override
    public void initialize(MontoyaApi api) {
        api.extension().setName("ParamStorm");

        SwingUtilities.invokeLater(() -> {
            ParamStormTab tab = new ParamStormTab(api);
            // Lấy font/màu/spacing theo theme của Burp — không đụng global Look&Feel.
            // applyTheme() tự cài lại renderer sau đó, vì theme ghi đè cell renderer.
            tab.applyTheme();
            api.userInterface().registerSuiteTab("ParamStorm", tab.uiComponent());
            api.userInterface().registerContextMenuItemsProvider(
                    new SendToContextMenu(tab::addRequests, tab::addSelectionRequest));
            api.logging().logToOutput("ParamStorm loaded");
        });
    }
}

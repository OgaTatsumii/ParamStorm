package paramstorm.ui;

import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.ui.contextmenu.ContextMenuEvent;
import burp.api.montoya.ui.contextmenu.ContextMenuItemsProvider;

import javax.swing.*;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Thêm mục "Send to ParamStorm" vào menu chuột phải; đẩy request đã chọn cho tab. */
public final class SendToContextMenu implements ContextMenuItemsProvider {

    private final Consumer<List<HttpRequestResponse>> onSend;

    public SendToContextMenu(Consumer<List<HttpRequestResponse>> onSend) {
        this.onSend = onSend;
    }

    @Override
    public List<Component> provideMenuItems(ContextMenuEvent event) {
        List<HttpRequestResponse> selected = new ArrayList<>(event.selectedRequestResponses());
        if (selected.isEmpty()) {
            event.messageEditorRequestResponse().ifPresent(m -> selected.add(m.requestResponse()));
        }
        if (selected.isEmpty()) {
            return List.of();
        }
        JMenuItem item = new JMenuItem("Send to ParamStorm (" + selected.size() + ")");
        item.addActionListener(e -> onSend.accept(selected));
        return List.of(item);
    }
}

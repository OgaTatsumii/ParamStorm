package paramstorm.ui;

import burp.api.montoya.core.Range;
import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.ui.contextmenu.ContextMenuEvent;
import burp.api.montoya.ui.contextmenu.ContextMenuItemsProvider;
import burp.api.montoya.ui.contextmenu.MessageEditorHttpRequestResponse;
import burp.api.montoya.ui.contextmenu.MessageEditorHttpRequestResponse.SelectionContext;

import javax.swing.*;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Menu chuột phải: "Send to ParamStorm" và "Send to ParamStorm (fuzz selection)". */
public final class SendToContextMenu implements ContextMenuItemsProvider {

    /** Một vùng bôi đen [start, end) trong request để fuzz. */
    public record Selection(HttpRequestResponse requestResponse, int start, int end) {
    }

    private final Consumer<List<HttpRequestResponse>> onSend;
    private final Consumer<Selection> onSendSelection;

    public SendToContextMenu(Consumer<List<HttpRequestResponse>> onSend,
                             Consumer<Selection> onSendSelection) {
        this.onSend = onSend;
        this.onSendSelection = onSendSelection;
    }

    @Override
    public List<Component> provideMenuItems(ContextMenuEvent event) {
        List<Component> items = new ArrayList<>();

        // Mục fuzz theo vùng bôi đen: chỉ hiện khi có vùng chọn trong phần REQUEST của editor.
        selectionOf(event).ifPresent(sel -> {
            JMenuItem item = new JMenuItem("Send to ParamStorm (fuzz selection)");
            item.addActionListener(e -> onSendSelection.accept(sel));
            items.add(item);
        });

        List<HttpRequestResponse> selected = new ArrayList<>(event.selectedRequestResponses());
        if (selected.isEmpty()) {
            event.messageEditorRequestResponse().ifPresent(m -> selected.add(m.requestResponse()));
        }
        if (!selected.isEmpty()) {
            JMenuItem item = new JMenuItem("Send to ParamStorm (" + selected.size() + ")");
            item.addActionListener(e -> onSend.accept(selected));
            items.add(item);
        }
        return items;
    }

    private java.util.Optional<Selection> selectionOf(ContextMenuEvent event) {
        if (event.messageEditorRequestResponse().isEmpty()) {
            return java.util.Optional.empty();
        }
        MessageEditorHttpRequestResponse editor = event.messageEditorRequestResponse().get();
        if (editor.selectionContext() != SelectionContext.REQUEST) {
            return java.util.Optional.empty();
        }
        return editor.selectionOffsets().flatMap(range -> toSelection(editor, range));
    }

    private java.util.Optional<Selection> toSelection(MessageEditorHttpRequestResponse editor, Range range) {
        int start = range.startIndexInclusive();
        int end = range.endIndexExclusive();
        if (end <= start) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(new Selection(editor.requestResponse(), start, end));
    }
}

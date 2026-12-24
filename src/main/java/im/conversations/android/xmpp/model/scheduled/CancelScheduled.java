package im.conversations.android.xmpp.model.scheduled;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/**
 * Element asking the server to drop a previously stored scheduled message.
 *
 * <pre>
 * &lt;cancel xmlns="urn:custom:scheduled" id="server-uuid"/&gt;
 * </pre>
 */
@XmlElement(name = "cancel")
public class CancelScheduled extends Extension {

    public CancelScheduled() {
        super(CancelScheduled.class);
    }

    public void setId(final String id) {
        this.setAttribute("id", id);
    }

    public String getId() {
        return this.getAttribute("id");
    }
}
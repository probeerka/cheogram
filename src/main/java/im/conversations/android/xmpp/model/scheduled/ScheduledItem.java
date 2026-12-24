package im.conversations.android.xmpp.model.scheduled;

import eu.siacs.conversations.xmpp.Jid;
import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/**
 * A single stored scheduled message as returned inside a {@link ScheduledQuery} response.
 *
 * <pre>
 * &lt;item xmlns="urn:custom:scheduled" id="..." to="..." deliver_at="..." preview="..."/&gt;
 * </pre>
 */
@XmlElement(name = "item")
public class ScheduledItem extends Extension {

    public ScheduledItem() {
        super(ScheduledItem.class);
    }

    public String getId() {
        return this.getAttribute("id");
    }

    public Jid getTo() {
        return this.getAttributeAsJid("to");
    }

    public long getDeliverAt() {
        return this.getLongAttribute("deliver_at");
    }

    public String getPreview() {
        return this.getAttribute("preview");
    }
}
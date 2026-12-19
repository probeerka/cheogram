package eu.siacs.conversations.ui.widget;

import android.text.Layout;
import android.text.Spannable;
import android.text.method.ArrowKeyMovementMethod;
import android.text.style.ClickableSpan;
import android.view.MotionEvent;
import android.widget.TextView;

public class ClickableMovementMethod extends ArrowKeyMovementMethod {

	@Override
	public boolean onTouchEvent(TextView widget, Spannable buffer, MotionEvent event) {
		// Just copied from android.text.method.LinkMovementMethod
		final int action = event.getAction();
		if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_DOWN) {
			int x = (int) event.getX();
			int y = (int) event.getY();
			x -= widget.getTotalPaddingLeft();
			y -= widget.getTotalPaddingTop();
			x += widget.getScrollX();
			y += widget.getScrollY();

			Layout layout = widget.getLayout();
			if (layout == null) {
				return false;
			}
			int line = layout.getLineForVertical(y);
			int off = layout.getOffsetForHorizontal(line, x);
			ClickableSpan[] link = buffer.getSpans(off, off, ClickableSpan.class);
			if (link.length != 0) {
				if (action == MotionEvent.ACTION_UP) {
					link[0].onClick(widget);
				}
				// consume both the down and the up of a link so the click also
				// works when the TextView itself is not clickable
				return true;
			} else {
				// do not consume anything else; taps, long presses and double
				// taps outside of links are handled by the parent view
				return false;
			}
		}
		return false;
	}

	public static ClickableMovementMethod getInstance() {
		if (sInstance == null) {
			sInstance = new ClickableMovementMethod();
		}
		return sInstance;
	}

	private static ClickableMovementMethod sInstance;
}
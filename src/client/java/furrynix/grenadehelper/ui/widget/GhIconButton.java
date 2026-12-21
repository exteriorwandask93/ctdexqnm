package furrynix.grenadehelper.ui.widget;

import furrynix.grenadehelper.ui.core.Icons;
import furrynix.grenadehelper.ui.core.Tr;

/** Square icon-only button; the tooltip carries its label. */
public class GhIconButton extends GhButton {
    public GhIconButton(Icons icon, String tooltipKey, Variant variant, Runnable onClick) {
        super(null, variant, onClick);
        icon(icon);
        setTooltip(Tr.t(tooltipKey));
    }
}

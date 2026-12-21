package furrynix.grenadehelper.ui.widget;

/** A component whose height depends on its width or on an animation; its container lays it out again when it changes. */
public interface GhSized {
    int heightFor(int width);
}

package com.abovethememe.fabric.client;

import java.util.function.Predicate;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** The minute inputs and optional print label also accept pasting. */
public final class PhotoEditBox extends EditBox {
    private Predicate<String> filter;
    public PhotoEditBox(Font font,int x,int y,int width,int height,Component label) {
        super(font,x,y,width,height,label);
    }
    public void setFilter(Predicate<String> filter) { this.filter=filter; }
    @Override public void setValue(String text) {
        if (filter==null || filter.test(text)) super.setValue(text);
    }
    @Override public void insertText(String fragment) {
        if (filter==null || filter.test(fragment)) super.insertText(fragment);
    }
}

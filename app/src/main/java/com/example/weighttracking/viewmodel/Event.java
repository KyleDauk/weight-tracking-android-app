/*
 * File:     Event.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Wraps a one-time message sent from a ViewModel to its screen.
 */
package com.example.weighttracking.viewmodel;

/**
 * A value that should be acted on once.
 *
 * LiveData replays its latest value to every new observer. That is right for
 * state such as "the list of weights", but wrong for actions such as "show a
 * Saved toast" or "close this screen": after a screen rotation the toast
 * would appear again. Observers call {@link #getIfNotHandled()}, which
 * returns the content only the first time.
 */
public final class Event<T> {

    private final T content;
    private boolean handled;

    public Event(T content) {
        this.content = content;
    }

    /** Returns the content the first time it is called, then null. */
    public synchronized T getIfNotHandled() {
        if (handled) {
            return null;
        }
        handled = true;
        return content;
    }

    /** Returns the content whether or not it was handled (for tests). */
    public T peek() {
        return content;
    }
}

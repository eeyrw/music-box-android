package com.yuan.musicbox.audio;

import android.util.Log;

import java.util.concurrent.LinkedBlockingQueue;


public abstract class Player {

    private void processState() throws InterruptedException {
        UIMessage currentMessage = mUIMessageQueue.take();
        Log.d(TAG, "processState: New Messege " + currentMessage.toString());
        try {
            switch (mState) {
                case STOP:
                    if (currentMessage == UIMessage.PLAY_KEY) {
                        internalPlay();
                        updateState(PlayerState.PLAYING);
                    }
                    break;
                case PLAYING:
                case RESUME:
                    if (currentMessage == UIMessage.PAUSE_KEY) {
                        internalPause();
                        updateState(PlayerState.PAUSE);
                    } else if (currentMessage == UIMessage.STOP_KEY) {
                        internalStop();
                        updateState(PlayerState.STOP);
                    } else if (currentMessage == UIMessage.GO_TO_BACK) {
                        internalPause();
                        updateState(PlayerState.PAUSE_BY_OS);
                    }
                    break;
                case PAUSE:
                    if (currentMessage == UIMessage.PLAY_KEY) {
                        internalResume();
                        updateState(PlayerState.RESUME);
                    } else if (currentMessage == UIMessage.STOP_KEY) {
                        internalStop();
                        updateState(PlayerState.STOP);
                    }
                    break;
                case PAUSE_BY_OS:
                    if (currentMessage == UIMessage.PLAY_KEY || currentMessage == UIMessage.RETURN_FROM_BACK) {
                        internalResume();
                        updateState(PlayerState.RESUME);
                    } else if (currentMessage == UIMessage.STOP_KEY) {
                        internalStop();
                        updateState(PlayerState.STOP);
                    }
                    break;
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "state transition failed: " + currentMessage, e);
        }
    }

    public enum UIMessage {PLAY_KEY, STOP_KEY, PAUSE_KEY, GO_TO_BACK, RETURN_FROM_BACK}

    ;

    public Player(PlayerEventListener listener) {
        mListener = listener;
        mRunning = true;
        mUIMessageQueue = new LinkedBlockingQueue<UIMessage>();
        mState = PlayerState.STOP;
        mThread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    while (mRunning)
                        processState();
                } catch (InterruptedException e) {
                    // release() interrupts the blocking take(); exit quietly.
                }
            }
        });
        mThread.start();
    }

    private final String TAG = Player.class.getSimpleName();
    private PlayerState mState;
    private PlayerState mLastState;
    private LinkedBlockingQueue<UIMessage> mUIMessageQueue;
    private Thread mThread;
    private volatile boolean mRunning;
    private volatile PlayerEventListener mListener;

    /**
     * Stops the worker thread and releases the listener reference.
     * Must be called before the owning Activity is destroyed.
     */
    public void release() {
        mRunning = false;
        Thread thread = mThread;
        mThread = null;
        if (thread != null && thread != Thread.currentThread()) {
            thread.interrupt();
            try {
                thread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        if (mUIMessageQueue != null) {
            mUIMessageQueue.clear();
        }
        mListener = null;
    }


    protected abstract void internalPlay();

    protected abstract void internalPause();

    protected abstract void internalResume();

    protected abstract void internalStop();

    public enum PlayerState {
        STOP, PLAYING, PAUSE, RESUME, PAUSE_BY_OS,
    }


    private void updateState(PlayerState state) {
        mLastState = mState;
        mState = state;
        if (mLastState != mState && mListener != null)
            mListener.onPlayStateChange(mState);
    }

    private void enqueue(UIMessage message) {
        try {
            mUIMessageQueue.put(message);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public void play() {
        enqueue(UIMessage.PLAY_KEY);
    }

    public void stop() {
        enqueue(UIMessage.STOP_KEY);
    }

    public void pause() {
        enqueue(UIMessage.PAUSE_KEY);
    }

    public void goToBack() {
        enqueue(UIMessage.GO_TO_BACK);
    }

    public void returnFromBack() {
        enqueue(UIMessage.RETURN_FROM_BACK);
    }
}

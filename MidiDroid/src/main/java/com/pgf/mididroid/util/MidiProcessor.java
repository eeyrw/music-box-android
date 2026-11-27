//////////////////////////////////////////////////////////////////////////////
//	Copyright 2011 Alex Leffelman
//	
//	Licensed under the Apache License, Version 2.0 (the "License");
//	you may not use this file except in compliance with the License.
//	You may obtain a copy of the License at
//	
//	http://www.apache.org/licenses/LICENSE-2.0
//	
//	Unless required by applicable law or agreed to in writing, software
//	distributed under the License is distributed on an "AS IS" BASIS,
//	WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
//	See the License for the specific language governing permissions and
//	limitations under the License.
//////////////////////////////////////////////////////////////////////////////

package com.pgf.mididroid.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Iterator;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import com.pgf.mididroid.event.MidiEvent;
import com.pgf.mididroid.MidiFile;
import com.pgf.mididroid.MidiTrack;
import com.pgf.mididroid.event.meta.Tempo;
import com.pgf.mididroid.event.meta.TimeSignature;

public class MidiProcessor
{
    private static final int PROCESS_RATE_MS = 8;

    private final Map<Class<? extends MidiEvent>, List<MidiEventListener>> mEventsToListeners =
            new ConcurrentHashMap<>();
    private final Map<MidiEventListener, List<Class<? extends MidiEvent>>> mListenersToEvents =
            new ConcurrentHashMap<>();

    private MidiFile mMidiFile;
    private volatile boolean mRunning;
    private volatile double mTicksElapsed;
    private volatile long mMsElapsed;
    private Thread mThread;

    private int mMPQN;
    private int mPPQ;

    private MetronomeTick mMetronome;
    private volatile MidiTrackEventQueue[] mEventQueues;

    public MidiProcessor(MidiFile input)
    {

        mMidiFile = input;

        mMPQN = Tempo.DEFAULT_MPQN;
        mPPQ = mMidiFile.getResolution();
        if(mPPQ <= 0)
        {
            mPPQ = MidiFile.DEFAULT_RESOLUTION;
        }

        mEventsToListeners.clear();
        mListenersToEvents.clear();
        mMetronome = new MetronomeTick(new TimeSignature(), mPPQ);

        this.reset();
    }

    public synchronized void start()
    {
        if(mRunning)
            return;

        joinPreviousThread();

        mRunning = true;
        mThread = new Thread(new Runnable()
        {
            public void run()
            {
                process();
            }
        });
        mThread.start();
    }

    public synchronized void stop()
    {
        mRunning = false;
    }

    private void joinPreviousThread()
    {
        Thread previous = mThread;
        if(previous != null && previous != Thread.currentThread())
        {
            try
            {
                previous.join(1000);
            }
            catch(InterruptedException e)
            {
                Thread.currentThread().interrupt();
            }
        }
        mThread = null;
    }

    public synchronized void reset()
    {

        mRunning = false;
        joinPreviousThread();

        mTicksElapsed = 0;
        mMsElapsed = 0;

        mMetronome.setTimeSignature(new TimeSignature());

        ArrayList<MidiTrack> tracks = mMidiFile.getTracks();

        MidiTrackEventQueue[] queues = new MidiTrackEventQueue[tracks.size()];
        for(int i = 0; i < tracks.size(); i++)
        {
            queues[i] = new MidiTrackEventQueue(tracks.get(i));
        }
        mEventQueues = queues;
    }

    public boolean isStarted()
    {
        return mTicksElapsed > 0;
    }

    public synchronized long getElapsedMs()
    {
        return mMsElapsed;
    }

    public boolean isRunning()
    {
        return mRunning;
    }

    protected void onStart(boolean fromBeginning)
    {

        Iterator<MidiEventListener> it = mListenersToEvents.keySet().iterator();

        while(it.hasNext())
        {

            MidiEventListener mel = it.next();
            mel.onStart(fromBeginning);
        }
    }

    protected void onStop(boolean finished)
    {

        Iterator<MidiEventListener> it = mListenersToEvents.keySet().iterator();

        while(it.hasNext())
        {

            MidiEventListener mel = it.next();
            mel.onStop(finished);
        }
    }

    public void registerEventListener(MidiEventListener mel, Class<? extends MidiEvent> event)
    {
        List<MidiEventListener> listeners = mEventsToListeners.computeIfAbsent(
                event, key -> new CopyOnWriteArrayList<>());
        listeners.add(mel);

        List<Class<? extends MidiEvent>> events = mListenersToEvents.computeIfAbsent(
                mel, key -> new CopyOnWriteArrayList<>());
        events.add(event);
    }

    public void unregisterEventListener(MidiEventListener mel)
    {
        List<Class<? extends MidiEvent>> events = mListenersToEvents.get(mel);
        if(events == null)
        {
            return;
        }

        for(Class<? extends MidiEvent> event : events)
        {
            List<MidiEventListener> listeners = mEventsToListeners.get(event);
            if(listeners != null)
            {
                listeners.remove(mel);
            }
        }

        mListenersToEvents.remove(mel);
    }

    public void unregisterEventListener(MidiEventListener mel, Class<? extends MidiEvent> event)
    {
        List<MidiEventListener> listeners = mEventsToListeners.get(event);
        if(listeners != null)
        {
            listeners.remove(mel);
        }

        List<Class<? extends MidiEvent>> events = mListenersToEvents.get(mel);
        if(events != null)
        {
            events.remove(event);
        }
    }

    public void unregisterAllEventListeners()
    {
        mEventsToListeners.clear();
        mListenersToEvents.clear();
    }

    protected void dispatch(MidiEvent event)
    {

        // Tempo and Time Signature events are always needed by the processor
        if(event.getClass().equals(Tempo.class))
        {
            mMPQN = ((Tempo) event).getMpqn();
        }
        else if(event.getClass().equals(TimeSignature.class))
        {

            boolean shouldDispatch = mMetronome.getBeatNumber() != 1;
            mMetronome.setTimeSignature((TimeSignature) event);

            if(shouldDispatch)
            {
                dispatch(mMetronome);
            }
        }

        this.sendOnEventForClass(event, event.getClass());
        this.sendOnEventForClass(event, MidiEvent.class);
    }

    private void sendOnEventForClass(MidiEvent event, Class<? extends MidiEvent> eventClass)
    {

        List<MidiEventListener> listeners = mEventsToListeners.get(eventClass);

        if(listeners == null)
        {
            return;
        }

        for(MidiEventListener mel : listeners)
        {
            mel.onEvent(event, mMsElapsed);
        }
    }

    private void process()
    {

        onStart(mTicksElapsed < 1);

        long lastNs = System.nanoTime();

        boolean finished = false;

        while(mRunning)
        {

            long nowNs = System.nanoTime();
            long msElapsed = (nowNs - lastNs) / 1000000L;

            if(msElapsed < PROCESS_RATE_MS)
            {
                try
                {
                    Thread.sleep(PROCESS_RATE_MS - msElapsed);
                }
                catch(Exception e)
                {
                }
                continue;
            }

            // Avoid a huge burst after the process was suspended for a long time.
            if(msElapsed > 250)
            {
                msElapsed = 250;
            }

            double ticksElapsed = MidiUtil.msToTicks(msElapsed, mMPQN, mPPQ);

            if(ticksElapsed < 1)
            {
                // Not enough time for one tick yet. Sleep instead of busy-looping.
                try
                {
                    Thread.sleep(PROCESS_RATE_MS);
                }
                catch(Exception e)
                {
                }
                continue;
            }

            if(mMetronome.update(ticksElapsed))
            {
                dispatch(mMetronome);
            }

            lastNs = nowNs;
            mMsElapsed += msElapsed;
            mTicksElapsed += ticksElapsed;

            boolean more = false;
            MidiTrackEventQueue[] queues = mEventQueues;
            for(int i = 0; i < queues.length; i++)
            {

                MidiTrackEventQueue queue = queues[i];
                if(!queue.hasMoreEvents())
                {
                    continue;
                }

                ArrayList<MidiEvent> events = queue.getNextEventsUpToTick(mTicksElapsed);
                for(MidiEvent event : events)
                {
                    this.dispatch(event);
                }

                if(queue.hasMoreEvents())
                {
                    more = true;
                }
            }

            if(!more)
            {
                finished = true;
                break;
            }
        }

        mRunning = false;
        onStop(finished);
    }

    private class MidiTrackEventQueue
    {

        private MidiTrack mTrack;
        private Iterator<MidiEvent> mIterator;
        private ArrayList<MidiEvent> mEventsToDispatch;
        private MidiEvent mNext;

        public MidiTrackEventQueue(MidiTrack track)
        {

            mTrack = track;

            mIterator = mTrack.getEvents().iterator();
            mEventsToDispatch = new ArrayList<MidiEvent>();

            if(mIterator.hasNext())
            {
                mNext = mIterator.next();
            }
        }

        public ArrayList<MidiEvent> getNextEventsUpToTick(double tick)
        {

            mEventsToDispatch.clear();

            while(mNext != null)
            {

                if(mNext.getTick() <= tick)
                {
                    mEventsToDispatch.add(mNext);

                    if(mIterator.hasNext())
                    {
                        mNext = mIterator.next();
                    }
                    else
                    {
                        mNext = null;
                    }
                }
                else
                {
                    break;
                }
            }

            return mEventsToDispatch;
        }

        public boolean hasMoreEvents()
        {
            return mNext != null;
        }
    }
}

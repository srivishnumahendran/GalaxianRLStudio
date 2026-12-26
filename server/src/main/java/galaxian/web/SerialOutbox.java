package galaxian.web;

import io.javalin.websocket.WsContext;
import java.util.ArrayDeque;
import java.util.concurrent.atomic.AtomicLong;
import org.eclipse.jetty.websocket.api.Callback;

/**
 * Per-connection outbound queue with at most one write in flight (Jetty 12 requires writes on a
 * session not to overlap). Game frames are dropped while frames are already queued, so a slow
 * client skips frames instead of buffering without bound; control messages are always queued,
 * and a client that stops reading entirely is disconnected.
 */
final class SerialOutbox implements GameSession.Outbox {
    static final int MAX_QUEUED_FRAMES = 2;
    static final int MAX_QUEUED_TOTAL = 256;

    private final WsContext ctx;
    private final AtomicLong framesDropped;
    private final ArrayDeque<String> queue = new ArrayDeque<>();
    private int queuedFrames;
    private final ArrayDeque<Boolean> isFrame = new ArrayDeque<>();
    private boolean writing;
    private boolean closed;
    private final Callback done = Callback.from(this::next, x -> next());

    SerialOutbox(WsContext ctx, AtomicLong framesDropped) {
        this.ctx = ctx;
        this.framesDropped = framesDropped;
    }

    @Override
    public boolean offerFrame(String text) {
        synchronized (this) {
            if (closed || !ctx.session.isOpen() || queuedFrames >= MAX_QUEUED_FRAMES) {
                framesDropped.incrementAndGet();
                return false;
            }
            queuedFrames++;
            enqueue(text, true);
        }
        pump();
        return true;
    }

    @Override
    public void send(String text) {
        synchronized (this) {
            if (closed || !ctx.session.isOpen()) {
                return;
            }
            if (queue.size() >= MAX_QUEUED_TOTAL) {
                closed = true;
            } else {
                enqueue(text, false);
            }
        }
        if (closed) {
            close(1008, "client not reading");
            return;
        }
        pump();
    }

    private void enqueue(String text, boolean frame) {
        queue.addLast(text);
        isFrame.addLast(frame);
    }

    private void pump() {
        String text;
        synchronized (this) {
            if (writing || queue.isEmpty() || closed) {
                return;
            }
            writing = true;
            text = queue.pollFirst();
            if (isFrame.pollFirst()) {
                queuedFrames--;
            }
        }
        try {
            ctx.session.sendText(text, done);
        } catch (RuntimeException e) {
            next();
        }
    }

    private void next() {
        synchronized (this) {
            writing = false;
        }
        pump();
    }

    @Override
    public void close(int code, String reason) {
        synchronized (this) {
            closed = true;
            queue.clear();
            isFrame.clear();
        }
        try {
            ctx.closeSession(code, reason);
        } catch (RuntimeException ignored) {
            // already closed
        }
    }
}

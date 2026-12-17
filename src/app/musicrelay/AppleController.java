package app.musicrelay;

import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

final class AppleController {
    private final Handler main = new Handler(Looper.getMainLooper());
    private ListenableFuture<MediaController> future;

    void release() {
        // Never block the main looper waiting for a controller callback.
        new Thread(this::drop, "release-media3").start();
    }

    private synchronized void drop() {
        if (future != null) MediaController.releaseFuture(future);
        future = null;
    }

    synchronized boolean send(Context ctx, String cmd, String value) {
        return sendOnce(ctx, cmd, value, true);
    }

    private boolean sendOnce(Context ctx, String cmd, String value, boolean retry) {
        try {
            if (future == null) {
                SessionToken token = new SessionToken(ctx, new ComponentName(AgentService.AM,
                        AgentService.AM + ".player.MediaPlaybackService"));
                future = new MediaController.Builder(ctx, token)
                        .setApplicationLooper(Looper.getMainLooper()).buildAsync();
            }
            MediaController controller = future.get(3, TimeUnit.SECONDS);
            FutureTask<Boolean> task = new FutureTask<>(() -> {
                if (!controller.isConnected()) throw new IllegalStateException("Disconnected");
                Player.Commands allowed = controller.getAvailableCommands();
                switch (cmd) {
                    case "mediaid":
                        if (!allowed.contains(Player.COMMAND_SET_MEDIA_ITEM)
                                && !allowed.contains(Player.COMMAND_CHANGE_MEDIA_ITEMS)) return false;
                        controller.setMediaItem(new MediaItem.Builder().setMediaId(value).build());
                        if (allowed.contains(Player.COMMAND_PREPARE)) controller.prepare();
                        controller.play();
                        break;
                    case "play": case "pause":
                        if (!allowed.contains(Player.COMMAND_PLAY_PAUSE)) return false;
                        controller.setPlayWhenReady("play".equals(cmd)); break;
                    case "next":
                        if (!allowed.contains(Player.COMMAND_SEEK_TO_NEXT)) return false;
                        controller.seekToNext(); break;
                    case "prev":
                        if (!allowed.contains(Player.COMMAND_SEEK_TO_PREVIOUS)) return false;
                        controller.seekToPrevious(); break;
                    case "seek":
                        if (!allowed.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) return false;
                        controller.seekTo(Long.parseLong(value)); break;
                    default: return false;
                }
                return true;
            });
            main.post(task);
            try {
                return task.get(1, TimeUnit.SECONDS);
            } finally {
                task.cancel(false);
            }
        } catch (Exception | LinkageError e) {
            Log.w("RelayMedia3", "Connection or command failed", e);
            drop();
            if (retry && e.getCause() instanceof IllegalStateException)
                return sendOnce(ctx, cmd, value, false);
            return false;
        }
    }
}

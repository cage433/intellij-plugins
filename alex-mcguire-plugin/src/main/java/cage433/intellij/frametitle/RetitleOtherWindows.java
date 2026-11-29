package cage433.intellij.frametitle;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectCloseListener;
import com.intellij.openapi.project.ProjectManager;
import com.intellij.openapi.startup.ProjectActivity;
import com.intellij.openapi.wm.WindowManager;
import com.intellij.openapi.wm.impl.FrameTitleBuilder;
import kotlin.Unit;
import kotlin.coroutines.Continuation;

import javax.swing.JFrame;

/**
 * Keeps every window titled by {@link ProjectOnlyFrameTitleBuilder} as projects come and go.
 * <p>
 * A window works out its title when it has reason to redraw it, so windows already open when
 * another project opens or closes keep a title worked out against the old set of projects: the
 * first topaz worktree stays `topaz` after its siblings arrive. So every window is retitled
 * whenever the set changes - on project open as a startup activity, on close as a listener.
 * <p>
 * Setting the frame's title is not enough on its own. ProjectFrameHelper keeps the project part
 * of the title it last worked out in a private field, and rebuilds the frame title from that
 * field whenever anything else in the title changes - an sbt import is enough. That would put the
 * stale `topaz` back, so each window also watches its own title and puts the right one back.
 */
public class RetitleOtherWindows implements ProjectActivity, ProjectCloseListener {

    private static final String WATCHED = "cage433.frametitle.watched";

    @Override
    public Object execute(Project project, Continuation<? super Unit> continuation) {
        retitleWindows(null);
        return Unit.INSTANCE;
    }

    @Override
    public void projectClosed(Project project) {
        retitleWindows(project);
    }

    private void retitleWindows(Project closed) {
        ApplicationManager.getApplication().invokeLater(() -> {
            for (Project project : ProjectManager.getInstance().getOpenProjects()) {
                if (project == closed || project.isDisposed()) {
                    continue;
                }
                JFrame frame = WindowManager.getInstance().getFrame(project);
                if (frame != null) {
                    watchTitle(frame);
                    applyTitle(project, frame);
                }
            }
        });
    }

    /**
     * The project is looked up from the frame each time rather than captured, as a frame can be
     * reused for another project.
     */
    private static void watchTitle(JFrame frame) {
        if (frame.getRootPane().getClientProperty(WATCHED) != null) {
            return;
        }
        frame.getRootPane().putClientProperty(WATCHED, Boolean.TRUE);
        frame.addPropertyChangeListener("title", event -> {
            Project project = projectOf(frame);
            if (project != null) {
                applyTitle(project, frame);
            }
        });
    }

    private static void applyTitle(Project project, JFrame frame) {
        String title = FrameTitleBuilder.getInstance().getProjectTitle(project);
        if (!title.equals(frame.getTitle())) {
            frame.setTitle(title);
        }
    }

    private static Project projectOf(JFrame frame) {
        for (Project project : ProjectManager.getInstance().getOpenProjects()) {
            if (!project.isDisposed() && WindowManager.getInstance().getFrame(project) == frame) {
                return project;
            }
        }
        return null;
    }
}

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/** Entry point: creates the 960x540 game window and starts the loop. */
public class Main {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Fun Guy");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

            GamePanel panel = new GamePanel();
            frame.setContentPane(panel);
            frame.setResizable(false);
            frame.pack();                       // content area becomes exactly 960x540
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);

            panel.start();
        });
    }
}

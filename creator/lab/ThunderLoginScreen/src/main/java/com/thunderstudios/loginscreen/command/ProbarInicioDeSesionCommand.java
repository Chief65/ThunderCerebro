package com.thunderstudios.loginscreen.command;

import com.thunderstudios.loginscreen.ThunderLoginScreenPlugin;
import com.thunderstudios.loginscreen.session.LoginScreenSession;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ProbarInicioDeSesionCommand implements CommandExecutor, TabCompleter {

    private final ThunderLoginScreenPlugin plugin;

    public ProbarInicioDeSesionCommand(ThunderLoginScreenPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Solo jugadores pueden probar la pantalla de inicio de sesion.");
            return true;
        }

        LoginScreenSession existing = plugin.getSessionManager().getSession(player);

        if (args.length > 0) {
            String sub = args[0].toLowerCase();
            if (sub.equals("salir") || sub.equals("exit") || sub.equals("stop") || sub.equals("cerrar")) {
                if (existing != null) {
                    plugin.getSessionManager().stopSession(player, false);
                    player.sendMessage(LoginScreenSession.colorize("&eHas cerrado la maqueta de inicio de sesión."));
                } else {
                    player.sendMessage(LoginScreenSession.colorize("&cNo tienes la pantalla de inicio activa."));
                }
                return true;
            }

            if (sub.equals("lado") || sub.equals("swap") || sub.equals("invertir")) {
                if (existing != null) {
                    existing.togglePlayerSide();
                    player.sendMessage(LoginScreenSession.colorize("&b⇄ Se ha invertido la disposición del personaje y el panel."));
                } else {
                    plugin.getSessionManager().startSession(player, LoginScreenSession.ScreenMode.LOGIN, false);
                }
                return true;
            }

            if (sub.equals("registro") || sub.equals("register") || sub.equals("reg")) {
                if (existing != null) {
                    existing.setMode(LoginScreenSession.ScreenMode.REGISTER);
                } else {
                    plugin.getSessionManager().startSession(player, LoginScreenSession.ScreenMode.REGISTER, true);
                }
                return true;
            }

            if (sub.equals("login") || sub.equals("entrar")) {
                if (existing != null) {
                    existing.setMode(LoginScreenSession.ScreenMode.LOGIN);
                } else {
                    plugin.getSessionManager().startSession(player, LoginScreenSession.ScreenMode.LOGIN, true);
                }
                return true;
            }

            if (sub.equals("cargar") || sub.equals("simular")) {
                if (existing != null) {
                    existing.triggerLoadingSequence();
                } else {
                    LoginScreenSession s = plugin.getSessionManager().startSession(player, LoginScreenSession.ScreenMode.LOGIN, true);
                    s.triggerLoadingSequence();
                }
                return true;
            }
        }

        // Si ya está dentro y ejecuta /probariniciodesesion sin argumentos, cerramos o reiniciamos
        if (existing != null) {
            plugin.getSessionManager().stopSession(player, false);
            player.sendMessage(LoginScreenSession.colorize("&eMaqueta cerrada. Ejecuta &f/probariniciodesesion &epara abrirla de nuevo."));
            return true;
        }

        plugin.getSessionManager().startSession(player, LoginScreenSession.ScreenMode.LOGIN, true);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return Arrays.asList("login", "registro", "lado", "simular", "salir");
        }
        return Collections.emptyList();
    }
}

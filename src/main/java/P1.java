import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class P1 {
    private static final long LIMITE_MAXIMO = 1_000_000L;
    private static final long SEGUNDOS_ESPERA = 3;

    public static void main(String[] argumentos) {
        try {
            if (argumentos.length > 0 && argumentos[0].equals("hilo-trabajador")) {
                ejecutarTrabajadorHilos(argumentos);
            } else if (argumentos.length > 0 && argumentos[0].equals("suma-trabajador")) {
                ejecutarTrabajadorSuma(argumentos);
            } else if (argumentos.length > 0 && argumentos[0].equals("parte-a")) {
                ejecutarParteA();
            } else if (argumentos.length > 0 && argumentos[0].equals("parte-b")) {
                ejecutarParteB(argumentos);
            } else {
                mostrarUso();
            }
        } catch (InterruptedException excepcion) {
            Thread.currentThread().interrupt();
            System.err.println("La aplicación fue interrumpida.");
            System.exit(1);
        } catch (Exception excepcion) {
            System.err.println("Error: " + excepcion.getMessage());
            System.exit(1);
        }
    }

    private static void ejecutarParteA() throws Exception {
        System.out.println("=== Parte A: proceso trabajador con dos hilos ===");
        System.out.println("El proceso principal representa al supervisor del taller; el trabajador ejecuta dos cálculos y combina su producción.");
        System.out.println("PID principal: " + ProcessHandle.current().pid());
        Process trabajador = prepararHijo("hilo-trabajador", "Taller-A").inheritIO().start();
        System.out.println("PID trabajador: " + trabajador.pid());
        System.out.println("¿Sigue vivo al consultarlo? " + trabajador.isAlive());
        int codigoSalidaTrabajador = trabajador.waitFor();
        System.out.println("Código de salida del trabajador: " + codigoSalidaTrabajador);
        System.out.println("¿Sigue vivo después de terminar? " + trabajador.isAlive());
    }

    private static void ejecutarTrabajadorHilos(String[] argumentos) throws InterruptedException {
        String etiqueta = argumentos.length > 1 ? argumentos[1] : "sin-etiqueta";
        System.out.println("Trabajador " + etiqueta + " | PID: " + ProcessHandle.current().pid());
        System.out.println("Pausa de observación: 2 segundos.");
        try {
            Thread.sleep(2_000);
        } catch (InterruptedException excepcion) {
            Thread.currentThread().interrupt();
            System.err.println("Trabajador interrumpido durante la pausa.");
            System.exit(1);
            return;
        }

        long[] resultados = new long[2];
        Thread hiloCuadrados = new Thread(() -> {
            System.out.println("Hilo " + Thread.currentThread().getName() + " | PID: " + ProcessHandle.current().pid());
            long suma = 0;
            for (int indice = 1; indice <= 100_000; indice++) {
                if (Thread.currentThread().isInterrupted()) return;
                suma += (long) indice * indice;
            }
            resultados[0] = suma;
        }, "suma-cuadrados");
        Thread hiloPares = new Thread(() -> {
            System.out.println("Hilo " + Thread.currentThread().getName() + " | PID: " + ProcessHandle.current().pid());
            long suma = 0;
            for (int indice = 2; indice <= 200_000; indice += 2) {
                if (Thread.currentThread().isInterrupted()) return;
                suma += indice;
            }
            resultados[1] = suma;
        }, "suma-pares");
        System.out.println("Estado de " + hiloCuadrados.getName() + " antes de iniciar: " + hiloCuadrados.getState());
        hiloCuadrados.start();
        hiloPares.start();
        try {
            hiloCuadrados.join();
            hiloPares.join();
        } catch (InterruptedException excepcion) {
            hiloCuadrados.interrupt();
            hiloPares.interrupt();
            try { hiloCuadrados.join(); hiloPares.join(); } catch (InterruptedException otraInterrupcion) { Thread.currentThread().interrupt(); }
            Thread.currentThread().interrupt();
            System.err.println("Trabajador interrumpido; se solicitó detener ambos hilos.");
            System.exit(1);
            return;
        }
        System.out.println("Estado de " + hiloCuadrados.getName() + " tras esperar: " + hiloCuadrados.getState());
        System.out.println("Resultado suma-cuadrados (1..100000): " + resultados[0]);
        System.out.println("Resultado suma-pares (2..200000): " + resultados[1]);
        System.out.println("Resultado combinado: " + (resultados[0] + resultados[1]));
    }

    private static void ejecutarParteB(String[] argumentos) throws Exception {
        if (argumentos.length != 5) {
            throw new IllegalArgumentException("Uso: parte-b <inferior> <superior> <trabajadores 2..4> <ok|error|lento|malformado>");
        }
        long limiteInferior = convertirALong(argumentos[1], "límite inferior");
        long limiteSuperior = convertirALong(argumentos[2], "límite superior");
        int numeroTrabajadores;
        try { numeroTrabajadores = Integer.parseInt(argumentos[3]); }
        catch (NumberFormatException excepcion) { throw new IllegalArgumentException("El número de trabajadores debe ser un entero entre 2 y 4."); }
        String modo = argumentos[4];
        if (limiteInferior < 1 || limiteSuperior < limiteInferior || limiteSuperior > LIMITE_MAXIMO)
            throw new IllegalArgumentException("Los límites deben cumplir 1 ≤ inferior ≤ superior ≤ 1.000.000.");
        if (numeroTrabajadores < 2 || numeroTrabajadores > 4) throw new IllegalArgumentException("Se requieren entre 2 y 4 trabajadores.");
        long cantidadNumeros = limiteSuperior - limiteInferior + 1;
        if (cantidadNumeros < numeroTrabajadores) throw new IllegalArgumentException("El intervalo debe contener al menos tantos números como trabajadores.");
        if (!List.of("ok", "error", "lento", "malformado").contains(modo))
            throw new IllegalArgumentException("Modo no válido. Use: ok, error, lento o malformado.");

        System.out.printf("=== Parte B: suma de %d a %d con %d procesos (modo %s) ===%n", limiteInferior, limiteSuperior, numeroTrabajadores, modo);
        Process[] procesos = new Process[numeroTrabajadores];
        boolean todoCorrecto = true;
        try {
            long cantidadBase = cantidadNumeros / numeroTrabajadores, resto = cantidadNumeros % numeroTrabajadores, inicioSiguiente = limiteInferior;
            for (int indice = 0; indice < numeroTrabajadores; indice++) {
                long cantidadAsignada = cantidadBase + (indice < resto ? 1 : 0);
                long finIntervalo = inicioSiguiente + cantidadAsignada - 1;
                String modoTrabajador = indice == numeroTrabajadores - 1 ? modo : "ok";
                procesos[indice] = prepararHijo("suma-trabajador", modoTrabajador).start();
                try (PrintWriter entrada = new PrintWriter(procesos[indice].getOutputStream(), true, StandardCharsets.UTF_8)) {
                    entrada.println(inicioSiguiente + " " + finIntervalo);
                }
                System.out.printf("Trabajador %d (PID %d): intervalo [%d, %d], %d números%n", indice + 1, procesos[indice].pid(), inicioSiguiente, finIntervalo, cantidadAsignada);
                inicioSiguiente = finIntervalo + 1;
            }

            long sumaTotal = 0;
            for (int indice = 0; indice < procesos.length; indice++) {
                Process proceso = procesos[indice];
                if (!proceso.waitFor(SEGUNDOS_ESPERA, TimeUnit.SECONDS)) {
                    System.err.println("Fallo en trabajador " + (indice + 1) + ": superó el límite de espera de 3 segundos.");
                    todoCorrecto = false;
                    break;
                }
                int codigoSalida = proceso.exitValue();
                String salidaEstandar = new String(proceso.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
                String salidaError = new String(proceso.getErrorStream().readAllBytes(), StandardCharsets.UTF_8).trim();
                if (codigoSalida != 0) {
                    System.err.println("Fallo en trabajador " + (indice + 1) + ": terminó con código " + codigoSalida
                            + (salidaError.isBlank() ? "." : " (" + salidaError + ")"));
                    todoCorrecto = false;
                    break;
                }
                if (!salidaEstandar.matches("[+-]?\\d+")) {
                    System.err.println("Fallo en trabajador " + (indice + 1) + ": respuesta malformada: «" + salidaEstandar + "».");
                    todoCorrecto = false;
                    break;
                }
                long sumaParcial;
                try { sumaParcial = Long.parseLong(salidaEstandar); }
                catch (NumberFormatException excepcion) {
                    System.err.println("Fallo en trabajador " + (indice + 1) + ": resultado fuera del rango numérico admitido.");
                    todoCorrecto = false;
                    break;
                }
                System.out.printf("Resultado parcial trabajador %d: %d%n", indice + 1, sumaParcial);
                sumaTotal = Math.addExact(sumaTotal, sumaParcial);
            }
            if (todoCorrecto) System.out.println("Total: " + sumaTotal);
        } finally {
            boolean interrumpidoDuranteLimpieza = false;
            for (Process proceso : procesos) {
                if (proceso != null && proceso.isAlive()) proceso.destroyForcibly();
            }
            for (Process proceso : procesos) {
                if (proceso == null) continue;
                while (proceso.isAlive()) {
                    try { proceso.waitFor(); }
                    catch (InterruptedException excepcion) {
                        interrumpidoDuranteLimpieza = true;
                        proceso.destroyForcibly();
                    }
                }
                cerrarSinError(proceso.getInputStream());
                cerrarSinError(proceso.getErrorStream());
                cerrarSinError(proceso.getOutputStream());
            }
            if (interrumpidoDuranteLimpieza) Thread.currentThread().interrupt();
        }
    }

    private static void ejecutarTrabajadorSuma(String[] argumentos) throws Exception {
        String modo = argumentos.length > 1 ? argumentos[1] : "ok";
        String linea;
        try (BufferedReader entrada = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            linea = entrada.readLine();
        }
        long limiteInferior, limiteSuperior;
        try {
            if (linea == null || !linea.trim().matches("\\d+\\s+\\d+")) throw new IllegalArgumentException();
            String[] limites = linea.trim().split("\\s+");
            limiteInferior = Long.parseLong(limites[0]);
            limiteSuperior = Long.parseLong(limites[1]);
            if (limiteInferior < 1 || limiteSuperior < limiteInferior || limiteSuperior > LIMITE_MAXIMO) throw new IllegalArgumentException();
        } catch (RuntimeException excepcion) {
            System.err.println("Entrada incorrecta: se esperaba una línea con dos límites válidos separados por un espacio.");
            System.exit(2);
            return;
        }
        if (modo.equals("error")) {
            System.err.println("Fallo simulado solicitado para este trabajador.");
            System.exit(3);
            return;
        }
        if (modo.equals("lento")) {
            try { Thread.sleep(10_000); }
            catch (InterruptedException excepcion) { Thread.currentThread().interrupt(); System.err.println("Espera interrumpida."); System.exit(3); return; }
        }
        if (modo.equals("malformado")) {
            System.out.println("respuesta-no-numerica");
            return;
        }
        long suma = 0;
        for (long numero = limiteInferior; numero <= limiteSuperior; numero++) suma = Math.addExact(suma, numero);
        System.out.println(suma);
    }

    private static long convertirALong(String valor, String etiqueta) {
        try { return Long.parseLong(valor); }
        catch (NumberFormatException excepcion) { throw new IllegalArgumentException("El " + etiqueta + " debe ser un número entero."); }
    }
    private static String obtenerEjecutableJava() {
        String ejecutable = System.getProperty("os.name").toLowerCase().contains("win") ? "java.exe" : "java";
        return System.getProperty("java.home") + java.io.File.separator + "bin" + java.io.File.separator + ejecutable;
    }
    private static ProcessBuilder prepararHijo(String... argumentos) {
        List<String> orden = new ArrayList<>();
        orden.add(obtenerEjecutableJava());
        orden.add("-cp");
        orden.add(System.getProperty("java.class.path"));
        orden.add(P1.class.getName());
        Collections.addAll(orden, argumentos);
        return new ProcessBuilder(orden);
    }
    private static void cerrarSinError(java.io.Closeable recurso) { try { recurso.close(); } catch (IOException ignorado) { } }
    private static void mostrarUso() {
        System.out.println("Uso:");
        System.out.println("  java Main parte-a");
        System.out.println("  java Main parte-b <inferior> <superior> <trabajadores 2..4> <ok|error|lento|malformado>");
    }

}



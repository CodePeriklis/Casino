package frout;

import java.io.*;
import java.net.*;
import java.security.SecureRandom;

import frout.Requests.RandomGenRequest;
import frout.Config.RuntimeConfig;

public class RandomGeneratorServer {
    public static void main(String[] args) {
        String bindHost = RuntimeConfig.getSrgBindHost();
        int srgPort = RuntimeConfig.getSrgPort();
        int backlog = RuntimeConfig.getSrgBacklog();

        try (ServerSocket serverSocket = new ServerSocket(
                srgPort,
                backlog,
                InetAddress.getByName(bindHost)
        )) {
            System.out.println("SRG Server running on " + bindHost + ":" + srgPort
                    + " with backlog=" + backlog);
            while (true) {
                Socket socket = serverSocket.accept();
                new Thread(() -> handleWorker(socket)).start();
            }
        } catch (IOException e) { e.printStackTrace(); }
    }

    // Διαχειρίζεται αίτημα worker και επιστρέφει (out.write) random αριθμό + hash
    private static void handleWorker(Socket socket) {
        try (ObjectInputStream in = new ObjectInputStream(socket.getInputStream());
             ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream())) {
            
            // Λήψη του secret S από το json του παιχνιδιού
            Object obj = in.readObject();

            if(obj instanceof RandomGenRequest){
                RandomGenRequest req = (RandomGenRequest) obj;
                String secret = (String) req.getHashKey();
                SecureRandom random = new SecureRandom();
                int randomNumber = random.nextInt(Integer.MAX_VALUE);
                
                // Υπολογισμός sha256(αριθμός + secret) 
                String hash = Sha256.sha256Hex(randomNumber + secret);
                
                out.writeInt(randomNumber);
                out.writeUTF(hash);
                out.flush();
                return ;
            }
            
            System.out.println("Unsupported object type received by RGS.");

            
        } catch (Exception e) { e.printStackTrace(); }
    }
}
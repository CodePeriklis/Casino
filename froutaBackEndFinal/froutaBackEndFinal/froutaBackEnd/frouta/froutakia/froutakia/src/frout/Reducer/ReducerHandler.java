package frout.Reducer;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.List;

import frout.Game;
import frout.PartialResults.GameProfitPartialResult;
import frout.GameProfitResult;
import frout.PartialResults.StatsPartialResult;
import frout.PartialResults.SearchPartialResult;
import frout.Requests.GameProfitReducerRequest;
import frout.Requests.ReducerRequest;
import frout.Requests.SearchReducerRequest;

class ReducerHandler extends Thread {

    private Socket socket;
    private ReducerServer reducer;

    public ReducerHandler(Socket socket, ReducerServer reducer) {
        this.socket = socket;
        this.reducer = reducer;
    }

    @Override
    public void run() {
        ObjectInputStream in = null;
        ObjectOutputStream out = null;
        try {
            in = new ObjectInputStream(socket.getInputStream());
            Object obj = in.readObject();

            //========================================================================
            //CASE 1: WORKER STELNEI PARTIAL RESULT
            // ---------- CASE 1: Stats partial result ----------
            if (obj instanceof StatsPartialResult) {
                StatsPartialResult pr = (StatsPartialResult) obj;
                System.out.println("Reducer received partial result from worker");

                //STELNOUME TO APOTELESMA STO REDUCERSERVER
                reducer.addStatResult(pr.getJobId(),pr.getValue());
                return;
            }

            // ---------- CASE 2: Search partial result ----------
            if (obj instanceof SearchPartialResult) {
                SearchPartialResult pr = (SearchPartialResult) obj;
                System.out.println("Reducer received search partial result from worker");
                reducer.addSearchResult(pr.getJobId(), pr.getGames());
                return;
            }
            
            //========================================================================
            //CASE 3: MASTER ZHTAEI TELIKA STATS APOTELESMAΤΑ
            if (obj instanceof ReducerRequest) {
                ReducerRequest req = (ReducerRequest) obj;
                System.out.println("Master requested final result for job "+req.getJobId());

                double result = reducer.getFinalStatResult(req.getJobId());

                out = writeReply(result);
                return;

            }
            
            //CASE 4: MASTER ZHTAEI TELIKA SEARCH APOTELESMAΤΑ
            if (obj instanceof SearchReducerRequest) {
                SearchReducerRequest req = (SearchReducerRequest) obj;
                System.out.println("Master requested search final result for job " + req.getJobId());

                List<Game> result = reducer.getFinalSearchResult(req.getJobId());

                out = writeReply(result);
                return;
            }
            //CASE 5: MASTER ZHTAEI PROFIT PAIXNIDIOY
            if (obj instanceof GameProfitPartialResult) {
                GameProfitPartialResult pr = (GameProfitPartialResult) obj;
                System.out.println("Reducer received game-profit partial result from worker");

                reducer.addGameProfitResult(pr.getJobId(), pr.getGameProfits());
                return;
            }
            if (obj instanceof GameProfitReducerRequest) {
                GameProfitReducerRequest req = (GameProfitReducerRequest) obj;
                System.out.println("Master requested final game-profit result for job " + req.getJobId());

                GameProfitResult result = reducer.getFinalGameProfitResult(req.getJobId());

                out = writeReply(result);
                return;
            }

            System.out.println("Reducer received unsupported object type.");


        } catch (RuntimeException e) {
            e.printStackTrace();
            try {
                out = writeReply("REDUCER_ERROR: " + e.getMessage());
            } catch (IOException ioException) {
                ioException.printStackTrace();
            }
        } catch (IOException | ClassNotFoundException e) {
            e.printStackTrace();
        } finally {
            try {
                if (in != null) in.close();
            } catch (IOException e) {
                e.printStackTrace();
            }

            try {
                if (out != null) out.close();
            } catch (IOException e) {
                e.printStackTrace();
            }

            try {
                if (socket != null) socket.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    // Γράφει response πίσω στον caller μέσω socket
    private ObjectOutputStream writeReply(Object payload) throws IOException {
        ObjectOutputStream o = new ObjectOutputStream(socket.getOutputStream());
        o.writeObject(payload);
        o.flush();
        return o;
    }
}

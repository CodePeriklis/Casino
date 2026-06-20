package frout;

import java.util.Scanner;

import frout.Client.Client;
import frout.Requests.*;


public class Manager  {

    //ΑΝΤΙ ΓΙΑ localhost ΘΑ ΠΡΕΠΕΙ ΝΑ ΜΠΕΙ ΤΟ IP ΤΟΥ ΥΠΟΛΟΓΙΣΤΗ ΤΟΥ MASTER (αν δεν ειναι στο ίδιο PC)
    private static final String MASTER_HOST = "localhost";  // Η διεύθυνση (host) του Master
    private static final int MASTER_PORT = 4321;            // Το port του Master

    private Scanner scanner; 

    public Manager() {
        this.scanner = new Scanner(System.in);
    }


    public void showMenu() {
        //emfanizei tis epiloges ston manager
        int choice=0;
        while (choice != 9) {
            System.out.println("1.Add a Game ");
            System.out.println("2.Remove a Game ");
            System.out.println("3.Change the risk of a game ");
            System.out.println("4.Show profit per game ");
            System.out.println("5.Show profit per player ");
            System.out.println("6.Change the maxBetOf a game ");
            System.out.println("7.Change the minBetOf a game ");
            System.out.println("8.Enable a removed game ");
            System.out.println("9.Exit ");
            System.out.println("Please select an option (1-9): ");
            choice = scanner.nextInt();


            if ( choice !=9) {
                handleUserChoice(choice);
            }
        }
    }

    private void handleUserChoice(int choice) {
        //apofasizei poia methodos tha klithei
        switch(choice) {
            case 1:
                addGame();
                break;
            case 2:
                removeGame();
                break;
            case 3:
                updateGameRisk();
                break;
            case 4:
                showProfitPerGame();
                break;
            case 5:
                showProfitPerPlayer();
                break;
            case 6:
                changeMaxBet();
                break;
            case 7:
                changeMinBet();
                break;
            case 8:
                enableRemovedGame();
                break;

            default:
                System.out.println("Invalid option. Please select 1-9");

        }
    }

    // Διαβάζει το όνομα game και στέλνει request αφαίρεσης στον Master
    private void removeGame() {
        scanner.nextLine();
        System.out.println("Please enter the name of the game to remove:");
        String gameName = scanner.nextLine();

        if (gameName == null || gameName.trim().isEmpty()) {
            System.out.println("Game name cannot be empty.");
            return;
        }

        System.out.println("Sending remove request for game: " + gameName);
        RemoveGameRequest request = new RemoveGameRequest(gameName.trim());
        sendRemoveRequestToMaster(request);
    }

    // Στέλνει remove game request στον Master
    private void sendRemoveRequestToMaster(RemoveGameRequest request) {
        Object response = sendRequestToMaster(request);
        System.out.println("Master response: " + response);
    }

    // Στέλνει enable game request στον Master
    private void sendEnableRequestToMaster(EnableGameRequest request) {
        Object response = sendRequestToMaster(request);
        System.out.println("Master response: " + response);
    }

    // Διαβάζει νέο risk level και στέλνει update risk request στον Master
    private void updateGameRisk() {

        scanner.nextLine();
        System.out.println("Please enter the name of the game: ");
        String gameName = scanner.nextLine();
        if (gameName == null || gameName.trim().isEmpty()) {
            System.out.println("Game name cannot be empty.");
            return;
        }
        System.out.println("Please enter the new risk of the game: ");
        String gameRisk = scanner.nextLine();
        if (gameRisk == null || gameRisk.trim().isEmpty()) {
            System.out.println("Game risk cannot be empty.");
            return;
        }

        if (!gameRisk.equals("low") && !gameRisk.equals("high") && !gameRisk.equals("medium")) {
            System.out.println("Game risk must be high/medium/low.");
            return;
        }

        System.out.println("Sending update risk request for game: " + gameName);
        UpdateRiskRequest request = new UpdateRiskRequest(gameRisk.trim(),gameName.trim());
        sendRiskRequestToMaster(request);

    }

    // Διαβάζει game name και στέλνει request επανενεργοποίησης στον Master
    private void enableRemovedGame() {
        scanner.nextLine();
        System.out.println("Please enter the name of the game you want to enable:");
        String gameName = scanner.nextLine();

        if (gameName == null || gameName.trim().isEmpty()) {
            System.out.println("Game name cannot be empty.");
            return;
        }
        EnableGameRequest request = new EnableGameRequest(gameName.trim());
        sendEnableRequestToMaster(request);
        System.out.println("Sending enable request for game: " + gameName);
    }

    // Στέλνει update risk request στον Master
    private void sendRiskRequestToMaster(UpdateRiskRequest request) {
        Object response = sendRequestToMaster(request);
        System.out.println("Master response: " + response);
    }

    // Ζητά και εμφανίζει τα συνολικά profits ανά game για έναν provider
    private void showProfitPerGame() {  //ο manager επιλέγει να δει το profit ανά provider.
    // Θα εμφανιστούν ta profits ton games ana provider
    //o  manager prepei na dosei os orisma to onoma tou provider
        try {
            scanner.nextLine();
            System.out.println("Please enter the name of the provider: ");
            String providerName = scanner.nextLine();

            if (providerName == null || providerName.trim().isEmpty()) {
                System.out.println("Provider name cannot be empty.");
                return;
            }

            GameProfitRequest request = new GameProfitRequest(providerName.trim());
            Object response = sendRequestToMaster(request);

            if (response == null) {
                System.out.println("No response from Master.");
                return;
            }

            if (response instanceof GameProfitResult) {
                GameProfitResult result = (GameProfitResult) response;

                System.out.println("\nProfit per game for provider: " + providerName);
                for (String gameName : result.getProfitsPerGame().keySet()) {
                    System.out.println(gameName + " -> " + result.getProfitsPerGame().get(gameName));
                }

                System.out.println("TOTAL PROFIT = " + result.getTotalProfit());
            } else {
                System.out.println("Unexpected response: " + response);
            }

        } catch (Exception e) {
            System.out.println("Show profit per game failed: " + e.getMessage());
        }

    }


    // Ζητά και εμφανίζει το συνολικό profit ενός συγκεκριμένου player
    private void showProfitPerPlayer() {
        try {
            scanner.nextLine();
            //o  manager prepei na dosei os orisma to id tou player
            System.out.println("Please enter the Player's ID: ");
            String player_id = scanner.nextLine();
            PlayerProfitRequest pprof_req = new PlayerProfitRequest(player_id);


            Object response = sendRequestToMaster(pprof_req);

            if (response == null) {
                System.out.println("No response from Master.");
                return;
            }
            if (response instanceof Double) {
                double profit = (Double) response;

                System.out.println("Player: " + player_id + " has total profit: " + profit);
            } else {
                System.out.println("Unexpected response: " + response);
            }

        }  catch (Exception e) {
            System.out.println("Search failed: " + e.getMessage());
        }

    }

    // Στέλνει οποιοδήποτε request στον Master και επιστρέφει την απάντηση
    private Object sendRequestToMaster(Object request) {
        return new Client(MASTER_HOST, MASTER_PORT).sendAndReceive(request);
    }
    
    // Στέλνει οποιοδήποτε request στον Master και επιστρέφει την απάντηση
    private void addGame() {
        //manager dinei path json
        //jsonn -> GameObject
        //send game ston master
        scanner.nextLine();
        System.out.println("Please enter the path of game json file");
        String jsonPath = scanner.nextLine();

        try {
            Game game = JsonLoader.loadGame(jsonPath);

            if (game == null) {
                System.out.println("Game is null! Check JSON file.");
                return;
            }



            Object response = sendGameToMaster(game); // METHODOS POY STELNEI TO GAME STO MASTER
            if (((String) response).equals("Failed to contact worker")) {
                System.out.println("No response from Master.The game already exists");

            } else {
                System.out.println("Game loaded successfully! ");
            }
            return;



        } catch (Exception e) {
            System.out.println("Error loading game");
            return;
        }

    }

    // Διαβάζει νέο minBet και στέλνει request αλλαγής στον Master
    private void changeMinBet() {
        try {
            scanner.nextLine();
            System.out.println("Please enter the name of the game: ");
            String gameName = scanner.nextLine();
            if (gameName == null || gameName.trim().isEmpty()) {
                System.out.println("Game name cannot be empty.");
                return;
            }
            System.out.println("Please enter the new minBet of the game: ");
            Double minBet = scanner.nextDouble();
            if (minBet == null) {
                System.out.println("MinBet cannot be empty.");
                return;
            }

            if (minBet<0.1) {
                System.out.println("MinBet cannot be < 0 .");
                return;
            }

            ChangeBetRequest betRequest = new ChangeBetRequest(gameName, minBet, 0.0);
            //TO 0 SHMAINEI OTI DEN THELO NA KANO ALLAGI STO MAXBET, ME ENDIAFEREI MONO H ALLAGH TOU MINBET
            changeBetRequestToMaster(betRequest);
        } catch (Exception e) {
            System.out.println("Something went wrong");
            return;
        }
    }

    
    // Διαβάζει νέο maxBet και στέλνει request αλλαγής στον Master
    private void changeMaxBet() {
        try {
            scanner.nextLine();
            System.out.println("Please enter the name of the game: ");
            String gameName = scanner.nextLine();
            if (gameName == null || gameName.trim().isEmpty()) {
                System.out.println("Game name cannot be empty.");
                return;
            }
            System.out.println("Please enter the new maxBet of the game: ");
            Double maxBet = scanner.nextDouble();
            if (maxBet == null) {
                System.out.println("MaxBet cannot be empty.");
                return;
            }

            if (maxBet <0) {
                System.out.println("MaxBet cannot be positive.");
                return;
            }

            ChangeBetRequest betRequest = new ChangeBetRequest(gameName, 0.0, maxBet);
            //TO 0 SHMAINEI OTI DEN THELO NA KANO ALLAGI STO MINBET, ME ENDIAFEREI MONO H ALLAGH TOU MAXBET
            changeBetRequestToMaster(betRequest);
        } catch (Exception e) {
            System.out.println("Something went wrong");
            return;
        }
    }

    // Στέλνει change bet request στον Master
    private void changeBetRequestToMaster(ChangeBetRequest request) {
        Object response = sendRequestToMaster(request);
        System.out.println("Master response: " + response);
    }

    // Στέλνει νέο Game object στον Master
    private Object sendGameToMaster(Game game) {
        Object response = sendRequestToMaster(game);
        System.out.println("Master response: " + response);
        return response;
    }


        public static void main(String[] args) {
            Manager app =new Manager();
            app.showMenu();


        }

}
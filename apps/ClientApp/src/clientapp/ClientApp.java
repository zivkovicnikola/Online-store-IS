/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package clientapp;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Scanner;
import javax.ws.rs.client.Client;
import javax.ws.rs.client.ClientBuilder;
import javax.ws.rs.client.Entity;
import javax.ws.rs.client.Invocation;
import javax.ws.rs.client.WebTarget;
import javax.ws.rs.core.Response;


/**
 *
 * @author Znikola
 */
public class ClientApp {

    private static final String BASE = "http://localhost:8080/centralServer/api/request";

    private static boolean loggedIn = false;
    private static String loggedRole = null;
    
    private static String basicAuthHeader = null;

    private static String enc(String s) {
        if (s == null) return "";
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static void resetLogin() {
        loggedIn = false;
        loggedRole = null;
        basicAuthHeader = null;
    }

    private static boolean isAdmin() {
        return loggedIn && loggedRole != null && loggedRole.equalsIgnoreCase("ADMIN");
    }

    private static void printResponse(Response r) {
        int status = r.getStatus();
        String body = "";
        try {
            body = r.readEntity(String.class);
        } catch (Exception ignored) {}

        if (body != null && !body.isEmpty()) System.out.println(body);
    }
    
    private static Invocation.Builder req(WebTarget t) {
        Invocation.Builder b = t.request();
        if (basicAuthHeader != null) b.header("Authorization", basicAuthHeader);
        return b;
    }

    private static String menu() {
        return ""
            + "\n=========== MENI ===========\n"
            + " 1) Kreiraj grad\n"
            + " 2) Kreiraj korisnika\n"
            + " 3) Dodaj novac korisniku\n"
            + " 4) Promeni adresu i grad\n"
            + " 5) Prikazi gradove\n"
            + " 6) Prikazi korisnike\n"
            + " 7) Kreiraj kategoriju (bez nadkategorije)\n"
            + " 8) Kreiraj kategoriju (sa nadkategorijom)\n"
            + " 9) Kreiraj artikal (bez opisa)\n"
            + "10) Kreiraj artikal (sa opisom)\n"
            + "11) Promeni cenu artikla\n"
            + "12) Postavi popust artiklu\n"
            + "13) Dodaj u korpu\n"
            + "14) Ukloni iz korpe\n"
            + "15) Dodaj u listu zelja\n"
            + "16) Ukloni iz liste zelja\n"
            + "17) Prikazi kategorije\n"
            + "18) Prikazi sve artikle prodavca\n"
            + "19) Prikazi moju korpu\n"
            + "20) Prikazi moju listu zelja\n"
            + "21) Placanje\n"
            + "22) Prikazi moje porudzbine\n"
            + "23) Prikazi sve transakcije\n"
            + "----------------------------\n"
            + "24) Logout\n"
            + " 0) Izlaz\n"
            + "============================\n";
    }

    private static void loginLoop(Client client, Scanner sc) {

        while (!loggedIn) {
            System.out.println("\n===== PRIJAVA =====");
            System.out.print("Username: ");
            String username = sc.nextLine().trim();

            System.out.print("Password: ");
            String password = sc.nextLine().trim();

            WebTarget t = client.target(BASE)
                    .path("login")
                    .path(enc(username))
                    .path(enc(password));

            Response r = t.request().post(null);

            String body = "";
            try { body = r.readEntity(String.class); } catch (Exception ignored) {}

            if (r.getStatus() != 200) {
                System.out.println("Neuspesna prijava");
                continue;
            }

            if (body != null && body.startsWith("Uspesna prijava|")) {
                String[] parts = body.split("\\|");
                if (parts.length >= 3) {
                    loggedIn = true;
                    loggedRole = parts[2].trim();
                    
                    String token = Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
                    basicAuthHeader = "Basic " + token;

                    System.out.println("Uspesno ulogovan");
                }
            } else {
                System.out.println("Neuspesna prijava");
            }
        }
    }

    private static boolean requireAdmin() {
        if (!loggedIn) {
            System.out.println("Niste ulogovani.");
            return false;
        }
        if (!isAdmin()) {
            System.out.println("Ova opcija je dozvoljena samo ADMIN korisniku.");
            return false;
        }
        return true;
    }

    private static boolean requireLogin() {
        if (!loggedIn) {
            System.out.println("Niste ulogovani.");
            return false;
        }
        return true;
    }

    public static void main(String[] args) {

        Scanner sc = new Scanner(System.in);
        Client client = ClientBuilder.newClient();

        while (true) {

            resetLogin();
            loginLoop(client, sc);

            while (loggedIn) {
                System.out.println(menu());
                System.out.print("Unesite opciju: ");
                String line = sc.nextLine().trim();
                if (line.isEmpty()) continue;

                int opt = Integer.parseInt(line);
                
                if (opt == 0) {
                    System.out.println("DOVIDJENA");
                    client.close();
                    return;
                }

                if (opt == 24) {
                    System.out.println("Logout");
                    resetLogin();
                    break;
                }

                try {
                    switch (opt) {

                        case 1: {
                            if (!requireAdmin()) break;

                            System.out.print("Unesite naziv grada: ");
                            String name = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("city")
                                    .path(enc(name));

                            Response r = req(t).post(null);
                            printResponse(r);
                            break;
                        }

                        case 2: {
                            if (!requireAdmin()) break;

                            System.out.print("Unesite username: ");
                            String u = sc.nextLine().trim();
                            System.out.print("Unesite password: ");
                            String p = sc.nextLine().trim();
                            System.out.print("Unesite ime: ");
                            String first = sc.nextLine().trim();
                            System.out.print("Unesite prezime: ");
                            String last = sc.nextLine().trim();
                            System.out.print("Unesite adresu: ");
                            String address = sc.nextLine().trim();
                            System.out.print("Unesite grad: ");
                            String city = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("user")
                                    .path(enc(u))
                                    .path(enc(p))
                                    .path(enc(first))
                                    .path(enc(last))
                                    .path(enc(address))
                                    .path(enc(city));

                            Response r = req(t).post(null);
                            printResponse(r);
                            break;
                        }

                        case 3: {
                            if (!requireAdmin()) break;

                            System.out.print("Unesite username: ");
                            String u = sc.nextLine().trim();
                            System.out.print("Iznos: ");
                            String amount = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("user")
                                    .path("money")
                                    .path(enc(u))
                                    .path(enc(amount));

                            Response r = req(t).put(Entity.text(""));
                            printResponse(r);
                            break;
                        }

                        case 4: {
                            if (!requireAdmin()) break;

                            System.out.print("Unesite username: ");
                            String u = sc.nextLine().trim();
                            System.out.print("Unesite novu adresu: ");
                            String address = sc.nextLine().trim();
                            System.out.print("Unesite novi grad: ");
                            String city = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("user")
                                    .path("address")
                                    .path(enc(u))
                                    .path(enc(address))
                                    .path(enc(city));

                            Response r = req(t).put(Entity.text(""));
                            printResponse(r);
                            break;
                        }

                        case 5: {
                            if (!requireAdmin()) break;

                            WebTarget t = client.target(BASE).path("cities");
                            Response r = req(t).get();
                            printResponse(r);
                            break;
                        }

                        case 6: {
                            if (!requireAdmin()) break;

                            WebTarget t = client.target(BASE).path("users");
                            Response r = req(t).get();
                            printResponse(r);
                            break;
                        }

                        case 7: {
                            if (!requireLogin()) break;

                            System.out.print("Unesite naziv kategorije: ");
                            String name = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("category")
                                    .path(enc(name));

                            Response r = req(t).post(null);
                            printResponse(r);
                            break;
                        }

                        case 8: {
                            if (!requireLogin()) break;

                            System.out.print("Unesite naziv kategorije: ");
                            String name = sc.nextLine().trim();
                            System.out.print("Unesite naziv nadkategorije: ");
                            String parent = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("category")
                                    .path(enc(name))
                                    .path(enc(parent));

                            Response r = req(t).post(null);
                            printResponse(r);
                            break;
                        }

                        case 9: {
                            if (!requireLogin()) break;

                            System.out.print("Unesite naziv artikla: ");
                            String name = sc.nextLine().trim();
                            System.out.print("Unesite cenu: ");
                            String price = sc.nextLine().trim();
                            System.out.print("Unesite popust (0-100): ");
                            String discount = sc.nextLine().trim();
                            System.out.print("Unesite naziv kategorije: ");
                            String category = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("item")
                                    .path(enc(name))
                                    .path(enc(price))
                                    .path(enc(discount))
                                    .path(enc(category));

                            Response r = req(t).post(null);
                            printResponse(r);
                            break;
                        }

                        case 10: {
                            if (!requireLogin()) break;

                            System.out.print("Unesite naziv artikla: ");
                            String name = sc.nextLine().trim();
                            System.out.print("Unesite opis: ");
                            String desc = sc.nextLine().trim();
                            System.out.print("Unesite cenu: ");
                            String price = sc.nextLine().trim();
                            System.out.print("Unesite popust (0-100): ");
                            String discount = sc.nextLine().trim();
                            System.out.print("Unesite naziv kategorije: ");
                            String category = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("item")
                                    .path(enc(name))
                                    .path(enc(desc))
                                    .path(enc(price))
                                    .path(enc(discount))
                                    .path(enc(category));

                            Response r = req(t).post(null);
                            printResponse(r);
                            break;
                        }

                        case 11: {
                            if (!requireLogin()) break;

                            System.out.print("Unesite item ID: ");
                            String itemId = sc.nextLine().trim();
                            System.out.print("Unesite novu cenu: ");
                            String newPrice = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("item")
                                    .path("price")
                                    .path(enc(itemId))
                                    .path(enc(newPrice));

                            Response r = req(t).put(Entity.text(""));
                            printResponse(r);
                            break;
                        }

                        case 12: {
                            if (!requireLogin()) break;

                            System.out.print("Unesite item ID: ");
                            String itemId = sc.nextLine().trim();
                            System.out.print("Unesite popust (0-100): ");
                            String discount = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("item")
                                    .path("discount")
                                    .path(enc(itemId))
                                    .path(enc(discount));

                            Response r = req(t).put(Entity.text(""));
                            printResponse(r);
                            break;
                        }

                        case 13: {
                            if (!requireLogin()) break;

                            System.out.print("Uneiste item ID: ");
                            String itemId = sc.nextLine().trim();
                            System.out.print("Unesite kolicinu: ");
                            String qty = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("cart")
                                    .path("add")
                                    .path(enc(itemId))
                                    .path(enc(qty));

                            Response r = req(t).post(null);
                            printResponse(r);
                            break;
                        }

                        case 14: {
                            if (!requireLogin()) break;

                            System.out.print("Unesite item ID: ");
                            String itemId = sc.nextLine().trim();
                            System.out.print("Unesite kolicinu: ");
                            String qty = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("cart")
                                    .path("remove")
                                    .path(enc(itemId))
                                    .path(enc(qty));

                            Response r = req(t).post(null);
                            printResponse(r);
                            break;
                        }

                        case 15: {
                            if (!requireLogin()) break;

                            System.out.print("Unesite item ID: ");
                            String itemId = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("wishlist")
                                    .path("add")
                                    .path(enc(itemId));

                            Response r = req(t).post(null);
                            printResponse(r);
                            break;
                        }

                        case 16: {
                            if (!requireLogin()) break;

                            System.out.print("Unesite item ID: ");
                            String itemId = sc.nextLine().trim();

                            WebTarget t = client.target(BASE)
                                    .path("wishlist")
                                    .path("remove")
                                    .path(enc(itemId));

                            Response r = req(t).post(null);
                            printResponse(r);
                            break;
                        }

                        case 17: {
                            if (!requireLogin()) break;

                            WebTarget t = client.target(BASE).path("categories");
                            Response r = req(t).get();
                            printResponse(r);
                            break;
                        }

                        case 18: {
                            if (!requireLogin()) break;

                            WebTarget t = client.target(BASE)
                                    .path("seller")
                                    .path("items");

                            Response r = req(t).get();
                            printResponse(r);
                            break;
                        }

                        case 19: {
                            if (!requireLogin()) break;

                            WebTarget t = client.target(BASE)
                                    .path("cart");

                            Response r = req(t).get();
                            printResponse(r);
                            break;
                        }

                        case 20: {
                            if (!requireLogin()) break;

                            WebTarget t = client.target(BASE)
                                    .path("wishlist");

                            Response r = req(t).get();
                            printResponse(r);
                            break;
                        }

                        case 21: {
                            if (!requireLogin()) break;

                            WebTarget t = client.target(BASE)
                                    .path("pay");

                            Response r = req(t).post(null);
                            printResponse(r);
                            break;
                        }

                        case 22: {
                            if (!requireLogin()) break;

                            WebTarget t = client.target(BASE)
                                    .path("orders")
                                    .path("buyer");

                            Response r = req(t).get();
                            printResponse(r);
                            break;
                        }

                        case 23: {
                            if (!requireLogin()) break;

                            WebTarget t = client.target(BASE).path("transactions");
                            Response r = req(t).get();
                            printResponse(r);
                            break;
                        }

                        default:
                            System.out.println("Nepostojeca opcija.");
                            break;
                    }

                } catch (Exception e) {
                    System.out.println("Greska: " + e.getMessage());
                }
            }
        }
    }
}
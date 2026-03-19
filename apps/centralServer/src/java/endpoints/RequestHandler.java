/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package endpoints;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.jms.ConnectionFactory;
import javax.jms.JMSConsumer;
import javax.jms.JMSContext;
import javax.jms.JMSProducer;
import javax.jms.Message;
import javax.jms.ObjectMessage;
import javax.jms.TextMessage;
import javax.jms.Topic;
import javax.naming.InitialContext;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.PUT;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.HttpHeaders;
import javax.ws.rs.core.Response;

/**
 *
 * @author Znikola
 */

@Path("request")
public class RequestHandler {

    private static final Logger LOG = Logger.getLogger(RequestHandler.class.getName());
    private static final long TIMEOUT_MS = 8000;
    
    private static class Creds {
        final String username;
        final String password;
        Creds(String u, String p) { this.username = u; this.password = p; }
    }

    private Creds readBasicAuthOrNull(HttpHeaders headers) {
        String auth = headers.getHeaderString(HttpHeaders.AUTHORIZATION);
        if (auth == null || auth.isEmpty()) return null;
        if (!auth.startsWith("Basic ")) return null;

        String b64 = auth.substring("Basic ".length()).trim();
        String decoded;
        try {
            decoded = new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return null;
        }

        int idx = decoded.indexOf(':');
        if (idx <= 0) return null;

        String u = decoded.substring(0, idx);
        String p = decoded.substring(idx + 1);
        if (u.isEmpty() || p.isEmpty()) return null;

        return new Creds(u, p);
    }
    
    private static class AuthInfo {
        final int userId;
        final String role;
        AuthInfo(int userId, String role) { this.userId = userId; this.role = role; }
    }

    private AuthInfo parseAuthEntity(Object entity) {
        if (entity == null) return null;
        String s = entity.toString();
        String[] p = s.split("\\|");
        if (p.length < 3) return null;
        try {
            int uid = Integer.parseInt(p[1].trim());
            String role = p[2].trim().toUpperCase();
            return new AuthInfo(uid, role);
        } catch (Exception e) {
            return null;
        }
    }

    private Response authRegistered(HttpHeaders headers) {
        Creds c = readBasicAuthOrNull(headers);
        if (c == null)
            return Response.status(Response.Status.UNAUTHORIZED).entity("Nedostaju kredencijali (Basic Auth)").build();

        Response r = sendRequest(c.username + "|" + c.password, 1, 1);
        if (r.getStatus() != 200) {
            return Response.status(Response.Status.UNAUTHORIZED).entity(r.getEntity()).build();
        }
        return r;
    }

    private boolean isAdminEntity(Object entity) {
        if (entity == null) return false;
        String s = entity.toString();
        String[] parts = s.split("\\|");
        if (parts.length < 3) return false;
        return "ADMIN".equalsIgnoreCase(parts[2].trim());
    }

    private Response requireRegistered(@Context HttpHeaders headers) {
        return authRegistered(headers);
    }

    private Response requireAdmin(@Context HttpHeaders headers) {
        Response auth = authRegistered(headers);
        if (auth.getStatus() != 200) return auth;

        if (!isAdminEntity(auth.getEntity()))
            return Response.status(Response.Status.FORBIDDEN).entity("Zabranjeno: potrebna ADMIN privilegija").build();

        return auth;
    }
    
    private Response sendRequest(String payload, int subsystem, int req) {

        String cid = UUID.randomUUID().toString();

        try {
            InitialContext ic = new InitialContext();

            ConnectionFactory cf = (ConnectionFactory) ic.lookup("jms/__defaultConnectionFactory");
            Topic tp = (Topic) ic.lookup("projectTopic");

            try (JMSContext context = cf.createContext()) {

                JMSProducer producer = context.createProducer();
                String selector = "id = 0 AND cid = '" + cid + "'";
                JMSConsumer consumer = context.createConsumer(tp, selector);

                TextMessage txt = context.createTextMessage(payload == null ? "" : payload);

                txt.setIntProperty("id", subsystem);
                txt.setIntProperty("req", req);
                txt.setStringProperty("cid", cid);

                producer.send(tp, txt);

                Message reply = consumer.receive(TIMEOUT_MS);

                if (reply == null)
                    return Response.status(Response.Status.GATEWAY_TIMEOUT)
                            .entity("Timeout: podsistem " + subsystem + " nije odgovorio").build();

                if (!(reply instanceof ObjectMessage))
                    return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                            .entity("Greska: neispravan tip odgovora").build();

                ObjectMessage obj = (ObjectMessage) reply;

                int status = obj.getIntProperty("status");
                Object data = obj.getObject();

                return Response.status(status).entity(data == null ? "" : data.toString()).build();
            }

        } catch (Exception ex) {
            LOG.log(Level.SEVERE, null, ex);
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Greska pri obradi zahteva: " + ex.getMessage()).build();
        }
    }
    
    private void sendBestEffort(String payload, int subsystem, int req) {
        Response r = sendRequest(payload, subsystem, req);
        if (r.getStatus() >= 400)
            LOG.warning("BestEffort fail subsystem=" + subsystem + " req=" + req + " status=" + r.getStatus() + " msg=" + r.getEntity());
    }

    @POST
    @Path("login/{username}/{password}")
    public Response login(@PathParam("username") String username, @PathParam("password") String password) {

        String payload = username + "|" + password;
        return sendRequest(payload, 1, 1);
    }

    @POST
    @Path("city/{name}")
    public Response createCity(@Context HttpHeaders headers, @PathParam("name") String name) {

        Response auth = requireAdmin(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        try {
            name = URLDecoder.decode(name, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            Logger.getLogger(RequestHandler.class.getName()).log(Level.SEVERE, null, ex);
        }
        
        String payload = name;
        return sendRequest(payload, 1, 2);
    }

    @POST
    @Path("user/{username}/{password}/{first}/{last}/{address}/{city}")
    public Response createUser(@Context HttpHeaders headers, @PathParam("username") String username, @PathParam("password") String password, @PathParam("first") String first,
                               @PathParam("last") String last, @PathParam("address") String address, @PathParam("city") String city) {

        Response auth = requireAdmin(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        try {
            address = URLDecoder.decode(address, "UTF-8");
            city = URLDecoder.decode(city, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            Logger.getLogger(RequestHandler.class.getName()).log(Level.SEVERE, null, ex);
        }      
        
        String payload = username + "|" + password + "|" + first + "|" + last + "|" + address + "|" + city;

        Response r = sendRequest(payload, 1, 3);
        if (r.getStatus() != 200) return r;

        String entity = (String) r.getEntity();
        String[] parts = entity.split("\\|");
        int id = Integer.parseInt(parts[1]);

        String newPayload = id + "|" + address + "|" + city;

        sendBestEffort(newPayload, 2, 3);
        sendBestEffort(newPayload, 3, 3);

        return r;
    }

    @PUT
    @Path("user/money/{username}/{amount}")
    public Response addMoney(@Context HttpHeaders headers, @PathParam("username") String username, @PathParam("amount") String amount) {

        Response auth = requireAdmin(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        String payload = username + "|" + amount;
        return sendRequest(payload, 1, 4);
    }

    @PUT
    @Path("user/address/{username}/{address}/{city}")
    public Response changeAddressAndCity(@Context HttpHeaders headers, @PathParam("username") String username, @PathParam("address") String address, @PathParam("city") String city) {

        Response auth = requireAdmin(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        try {
            address = URLDecoder.decode(address, "UTF-8");
            city = URLDecoder.decode(city, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            Logger.getLogger(RequestHandler.class.getName()).log(Level.SEVERE, null, ex);
        }
        
        String payload = username + "|" + address + "|" + city;

        Response r = sendRequest(payload, 1, 5);
        if (r.getStatus() != 200) return r;

        String entity = (String) r.getEntity();
        String[] parts = entity.split("\\|");
        int id = Integer.parseInt(parts[1]);

        String newPayload = id + "|" + address + "|" + city;

        sendBestEffort(newPayload, 3, 5);

        return r;
    }

    @GET
    @Path("cities")
    public Response getCities(@Context HttpHeaders headers) {
        
        Response auth = requireAdmin(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        return sendRequest("", 1, 15);
    }

    @GET
    @Path("users")
    public Response getUsers(@Context HttpHeaders headers) {
        
        Response auth = requireAdmin(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        return sendRequest("", 1, 16);
    }

    @POST
    @Path("category/{name}")
    public Response createCategorySimple(@Context HttpHeaders headers, @PathParam("name") String name) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        try {
            name = URLDecoder.decode(name, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            Logger.getLogger(RequestHandler.class.getName()).log(Level.SEVERE, null, ex);
        }
        
        return sendRequest(name, 2, 6);
    }

    @POST
    @Path("category/{name}/{parent}")
    public Response createCategoryWithParent(@Context HttpHeaders headers, @PathParam("name") String name, @PathParam("parent") String parent) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        try {
            name = URLDecoder.decode(name, "UTF-8");
            parent = URLDecoder.decode(parent, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            Logger.getLogger(RequestHandler.class.getName()).log(Level.SEVERE, null, ex);
        }
        
        String payload = name + "|" + parent;
        return sendRequest(payload, 2, 6);
    }

    @POST
    @Path("item/{name}/{price}/{discount}/{categoryName}")
    public Response createItemNoDesc(@Context HttpHeaders headers, @PathParam("name") String name, @PathParam("price") String price, @PathParam("discount") String discount,
                                    @PathParam("categoryName") String categoryName) {

        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        try {
            name = URLDecoder.decode(name, "UTF-8");
            categoryName = URLDecoder.decode(categoryName, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            Logger.getLogger(RequestHandler.class.getName()).log(Level.SEVERE, null, ex);
        }
        
        AuthInfo ai = parseAuthEntity(auth.getEntity());
        if (ai == null)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan auth odgovor").build();
        
        String payload = name + "|" + price + "|" + discount + "|" + categoryName + "|" + ai.userId;
        return sendRequest(payload, 2, 7);
    }

    @POST
    @Path("item/{name}/{desc}/{price}/{discount}/{categoryName}")
    public Response createItemWithDesc(@Context HttpHeaders headers, @PathParam("name") String name, @PathParam("desc") String desc, @PathParam("price") String price,
                                        @PathParam("discount") String discount, @PathParam("categoryName") String categoryName) {

        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        try {
            name = URLDecoder.decode(name, "UTF-8");
            desc = URLDecoder.decode(desc, "UTF-8");
            categoryName = URLDecoder.decode(categoryName, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            Logger.getLogger(RequestHandler.class.getName()).log(Level.SEVERE, null, ex);
        }
        
        AuthInfo ai = parseAuthEntity(auth.getEntity());
        if (ai == null)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan auth odgovor").build();
        
        String payload = name + "|" + desc + "|" + price + "|" + discount + "|" + categoryName + "|" + ai.userId;
        return sendRequest(payload, 2, 7);
    }

    @PUT
    @Path("item/price/{itemId}/{newPrice}")
    public Response changePrice(@Context HttpHeaders headers, @PathParam("itemId") String itemId, @PathParam("newPrice") String newPrice) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        AuthInfo ai = parseAuthEntity(auth.getEntity());
        if (ai == null)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan auth odgovor").build();
        
        String payload = ai.userId + "|" + itemId + "|" + newPrice;
        return sendRequest(payload, 2, 8);
    }

    @PUT
    @Path("item/discount/{itemId}/{discount}")
    public Response putDiscount(@Context HttpHeaders headers, @PathParam("itemId") String itemId, @PathParam("discount") String discount) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        AuthInfo ai = parseAuthEntity(auth.getEntity());
        if (ai == null)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan auth odgovor").build();
     
        
        String payload = ai.userId + "|" + itemId + "|" + discount;
        return sendRequest(payload, 2, 9);
    }

    @POST
    @Path("cart/add/{itemId}/{qty}")
    public Response addToCart(@Context HttpHeaders headers, @PathParam("itemId") String itemId, @PathParam("qty") String qty) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        AuthInfo ai = parseAuthEntity(auth.getEntity());
        if (ai == null)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan auth odgovor").build();
     
        String payload = ai.userId + "|" + itemId + "|" + qty;
        return sendRequest(payload, 2, 10);
    }

    @POST
    @Path("cart/remove/{itemId}/{qty}")
    public Response removeFromCart(@Context HttpHeaders headers, @PathParam("itemId") String itemId, @PathParam("qty") String qty) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        AuthInfo ai = parseAuthEntity(auth.getEntity());
        if (ai == null)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan auth odgovor").build();

        String payload = ai.userId + "|" + itemId + "|" + qty;
        return sendRequest(payload, 2, 11);
    }

    @POST
    @Path("wishlist/add/{itemId}")
    public Response addToWishlist(@Context HttpHeaders headers, @PathParam("itemId") String itemId) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        AuthInfo ai = parseAuthEntity(auth.getEntity());
        if (ai == null)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan auth odgovor").build();

        String payload = ai.userId + "|" + itemId;
        return sendRequest(payload, 2, 12);
    }

    @POST
    @Path("wishlist/remove/{itemId}")
    public Response removeFromWishlist(@Context HttpHeaders headers, @PathParam("itemId") String itemId) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        AuthInfo ai = parseAuthEntity(auth.getEntity());
        if (ai == null)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan auth odgovor").build();

        String payload = ai.userId + "|" + itemId;
        return sendRequest(payload, 2, 13);
    }

    @GET
    @Path("categories")
    public Response getCategories(@Context HttpHeaders headers) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        return sendRequest("", 2, 17);
    }

    @GET
    @Path("seller/items")
    public Response getAllItemsFromSeller(@Context HttpHeaders headers) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        AuthInfo ai = parseAuthEntity(auth.getEntity());
        if (ai == null)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan auth odgovor").build();
        
        return sendRequest(String.valueOf(ai.userId), 2, 18);
    }

    @GET
    @Path("cart")
    public Response getAllItemsFromCart(@Context HttpHeaders headers) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        AuthInfo ai = parseAuthEntity(auth.getEntity());
        if (ai == null)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan auth odgovor").build();

        return sendRequest(String.valueOf(ai.userId), 2, 19);
    }

    @GET
    @Path("wishlist")
    public Response getAllItemsFromWishlist(@Context HttpHeaders headers) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        AuthInfo ai = parseAuthEntity(auth.getEntity());
        if (ai == null)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan auth odgovor").build();

        return sendRequest(String.valueOf(ai.userId), 2, 20);
    }

    @POST
    @Path("pay")
    public Response pay(@Context HttpHeaders headers) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        AuthInfo ai = parseAuthEntity(auth.getEntity());
        if (ai == null)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan auth odgovor").build();

        return sendRequest(String.valueOf(ai.userId), 3, 14);
    }

    @GET
    @Path("orders/buyer")
    public Response getAllOrdersFromBuyer(@Context HttpHeaders headers) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        AuthInfo ai = parseAuthEntity(auth.getEntity());
        if (ai == null)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan auth odgovor").build();

        return sendRequest(String.valueOf(ai.userId), 3, 21);
    }

    @GET
    @Path("orders")
    public Response getOrders(@Context HttpHeaders headers) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        return sendRequest("", 3, 22);
    }

    @GET
    @Path("transactions")
    public Response getTransactions(@Context HttpHeaders headers) {
        
        Response auth = requireRegistered(headers);
        if (auth.getStatus() != 200)
            return auth;
        
        return sendRequest("", 3, 23);
    }
}

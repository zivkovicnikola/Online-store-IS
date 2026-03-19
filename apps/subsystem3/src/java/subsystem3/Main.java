/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package subsystem3;

import entities.OrderItem;
import entities.OrderItemPK;
import entities.Orders;
import entities.Ss3User;
import entities.Transactions;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.annotation.Resource;
import javax.jms.ConnectionFactory;
import javax.jms.JMSConsumer;
import javax.jms.JMSContext;
import javax.jms.JMSException;
import javax.jms.JMSProducer;
import javax.jms.Message;
import javax.jms.ObjectMessage;
import javax.jms.TextMessage;
import javax.jms.Topic;
import javax.persistence.EntityManager;
import javax.persistence.EntityManagerFactory;
import javax.persistence.Persistence;
import javax.persistence.TypedQuery;
import javax.ws.rs.core.Response;

/**
 *
 * @author Znikola
 */
public class Main {

    @Resource(lookup="jms/__defaultConnectionFactory")
    private static ConnectionFactory connFactory;
    
    @Resource(lookup="projectTopic")
    private static Topic topic;
    
    private static EntityManagerFactory emf = Persistence.createEntityManagerFactory("subsystem3PU");
    private static EntityManager em = emf.createEntityManager();
    
    public static Response getAllOrdersFromBuyer(int buyerId) {

        if (buyerId <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();

        Ss3User buyer = em.find(Ss3User.class, buyerId);
        
        if (buyer == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();
        
        List<Orders> orders = em.createQuery("SELECT o FROM Orders o WHERE o.buyerUserId = :buyer", Orders.class).setParameter("buyer", buyer).getResultList();

        if (orders.isEmpty()) 
            return Response.status(Response.Status.NO_CONTENT).entity("Korisnik nema porudbine").build();

        StringBuilder sb = new StringBuilder();
        sb.append("order_id | buyer_id | created_at | address | city | total_price | status \n");

        for (Orders o : orders) {

            sb.append(o.getId());
            sb.append(" ");
            sb.append(o.getBuyerUserId().getId());
            sb.append(" ");
            sb.append(o.getCreatedAt());
            sb.append(" ");
            sb.append(o.getDeliveryAddress());
            sb.append(" ");
            sb.append(o.getDeliveryCity());
            sb.append(" ");
            sb.append(o.getTotalPrice());
            sb.append(" ");
            sb.append(o.getStatus());
            sb.append("\n");
        }

        return Response.status(Response.Status.OK).entity(sb.toString()).build();
    }
    
    public static Response getOrders() {
        
        TypedQuery<Orders> tq = em.createQuery("SELECT o FROM Orders o", Orders.class);
        List<Orders> orders = tq.getResultList();
        
        if (orders.isEmpty())
            return Response.status(Response.Status.NO_CONTENT).entity("Nema narudbina").build();
        
        StringBuilder sb = new StringBuilder();
        sb.append("order_id | buyer_id | created_at | address | city | total_price | status \n");

        for (Orders o : orders) {

            sb.append(o.getId());
            sb.append(" ");
            sb.append(o.getBuyerUserId().getId());
            sb.append(" ");
            sb.append(o.getCreatedAt());
            sb.append(" ");
            sb.append(o.getDeliveryAddress());
            sb.append(" ");
            sb.append(o.getDeliveryCity());
            sb.append(" ");
            sb.append(o.getTotalPrice());
            sb.append(" ");
            sb.append(o.getStatus());
            sb.append("\n");
        }
        
        return Response.status(Response.Status.OK).entity(sb.toString()).build();
    }
    
    public static Response getTransactions() {
        
        TypedQuery<Transactions> tq = em.createQuery("SELECT t FROM Transactions t", Transactions.class);
        List<Transactions> transactions = tq.getResultList();
        
        if (transactions.isEmpty())
            return Response.status(Response.Status.NO_CONTENT).entity("Nema transakcija").build();
        
        StringBuilder sb = new StringBuilder();
        sb.append("transaction_id | order_id | amount | created_at \n");

        for (Transactions t : transactions) {

            sb.append(t.getId());
            sb.append(" ");
            sb.append(t.getOrderId().getId());
            sb.append(" ");
            sb.append(t.getAmount());
            sb.append(" ");
            sb.append(t.getCreatedAt());
            sb.append("\n");
        }
        
        return Response.status(Response.Status.OK).entity(sb.toString()).build();
    }
    
    private static ObjectMessage callPS2(JMSContext context, JMSProducer producer, int req, String text) throws JMSException {

        String cid = java.util.UUID.randomUUID().toString();

        TextMessage tm = context.createTextMessage(text == null ? "" : text);

        tm.setIntProperty("id", 2);
        tm.setIntProperty("idss", 3);
        tm.setIntProperty("req", req);
        tm.setStringProperty("cid", cid);

        String selector = "id = 0 AND idss = 2 AND cid = '" + cid + "'";
        JMSConsumer respConsumer = context.createConsumer(topic, selector);

        producer.send(topic, tm);

        Message resp = respConsumer.receive(8000);
        respConsumer.close();

        if (!(resp instanceof ObjectMessage)) return null;
        return (ObjectMessage) resp;
    }

    private static Response ps2GetCartForPayment(JMSContext context, JMSProducer producer, int buyerId) {

        try {
            ObjectMessage om = callPS2(context, producer, 24, String.valueOf(buyerId));
            if (om == null)
                return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Nema odgovora iz PS2").build();

            int status = om.getIntProperty("status");
            String payload = (String) om.getObject();

            return Response.status(status).entity(payload).build();

        } catch (Exception e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Greska pri pozivu PS2").build();
        }
    }

    private static Response ps2ClearCart(JMSContext context, JMSProducer producer, int buyerId) {

        try {
            ObjectMessage om = callPS2(context, producer, 25, String.valueOf(buyerId));
            if (om == null)
                return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Nema odgovora iz PS2").build();

            int status = om.getIntProperty("status");
            String payload = (String) om.getObject();

            return Response.status(status).entity(payload).build();

        } catch (Exception e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Greska pri pozivu PS2").build();
        }
    }
    
    private static Response ps1Call(JMSContext context, JMSProducer producer, int req, String payload) {

        String cid = java.util.UUID.randomUUID().toString();

        try {
            String selector = "id = 0 AND cid = '" + cid + "'";
            JMSConsumer consumer = context.createConsumer(topic, selector);

            TextMessage txt = context.createTextMessage(payload == null ? "" : payload);
            txt.setIntProperty("id", 1);
            txt.setIntProperty("req", req);
            txt.setStringProperty("cid", cid);

            producer.send(topic, txt);

            Message reply = consumer.receive(8000);
            consumer.close();

            if (reply == null)
                return Response.status(Response.Status.GATEWAY_TIMEOUT).entity("Timeout SS1").build();

            if (!(reply instanceof ObjectMessage))
                return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("SS1 vratio pogresan tip").build();

            ObjectMessage obj = (ObjectMessage) reply;
            int status = obj.getIntProperty("status");
            Object data = obj.getObject();

            return Response.status(status).entity(data == null ? "" : data.toString()).build();

        } catch (JMSException e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Greska JMS ka SS1").build();
        }
    }
    
    private static Response ps1HasFunds(JMSContext context, JMSProducer producer, int buyerId, BigDecimal total) {
        String payload = buyerId + "|" + total.toPlainString();
        return ps1Call(context, producer, 6, payload);
    }

    private static Response ps1Withdraw(JMSContext context, JMSProducer producer, int buyerId, BigDecimal total) {
        String payload = buyerId + "|" + total.toPlainString();
        return ps1Call(context, producer, 7, payload);
    }
    
    public static Response createUser(int id, String address, String cityName) {
            
        Ss3User user = new Ss3User();
        user.setId(id);
        user.setAddress(address);
        user.setCity(cityName);
        
        em.getTransaction().begin();
        em.persist(user);
        em.getTransaction().commit();
        
        return Response.status(Response.Status.OK).entity("Uspesno kreiran korisnik").build();
    }
    
    public static Response changeAddressAndCity(int id, String address, String cityName) {

        Ss3User user = em.find(Ss3User.class, id);
        
        em.getTransaction().begin();
        user.setAddress(address);
        user.setCity(cityName);
        em.getTransaction().commit();

        return Response.status(Response.Status.OK).entity("Uspesno promenjeni grad i adresa|").build();
    }
    
    public static Response pay(JMSContext context, JMSProducer producer, int buyerId) {

        if (buyerId <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();

        Response cartRsp = ps2GetCartForPayment(context, producer, buyerId);

        if (cartRsp.getStatus() != 200) {
            return Response.status(cartRsp.getStatus()).entity((String) cartRsp.getEntity()).build();
        }

        String payload = (String) cartRsp.getEntity();
        
        if (payload == null || payload.isEmpty())
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan payload iz PS2").build();

        String[] parts = payload.split("\\|", 2);
        if (parts.length != 2)
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan format korpe").build();

        String totalPart = parts[0];
        String itemsPart = parts[1];

        if (!totalPart.startsWith("TOTAL="))
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Neispravan TOTAL").build();

        BigDecimal total = new BigDecimal(totalPart.substring("TOTAL=".length()));

        if (itemsPart == null || itemsPart.trim().isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Korpa je prazna").build();
        
        
        String[] lines = itemsPart.split(";");

        Ss3User buyer = em.find(Ss3User.class, buyerId);
        if (buyer == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Nepostojeci korisnik").build();
        
        Response fundsResp = ps1HasFunds(context, producer, buyerId, total);
        if (fundsResp.getStatus() != 200)
            return Response.status(fundsResp.getStatus()).entity((String)fundsResp.getEntity()).build();
        
        Response wd = ps1Withdraw(context, producer, buyerId, total);
        if (wd.getStatus() != 200)
            return Response.status(wd.getStatus()).entity((String) wd.getEntity()).build();
        
        em.getTransaction().begin();
        try {

            Orders order = new Orders();
            order.setBuyerUserId(buyer);
            order.setCreatedAt(new Date());
            order.setDeliveryAddress(buyer.getAddress());
            order.setDeliveryCity(buyer.getCity());
            order.setTotalPrice(total);
            order.setStatus("PAID");

            em.persist(order);
            em.flush();

            for (String ln : lines) {
                if (ln == null || ln.trim().isEmpty()) continue;
                String[] f = ln.split(",");
                if (f.length != 4) {
                    throw new RuntimeException("Neispravan format stavke: " + ln);
                }

                int itemId = Integer.parseInt(f[0]);
                int sellerId = Integer.parseInt(f[1]);
                int qty = Integer.parseInt(f[2]);
                BigDecimal unitPrice = new BigDecimal(f[3]);

                if (qty <= 0) throw new RuntimeException("Neispravna kolicina");

                Ss3User seller = em.find(Ss3User.class, sellerId);
                if (seller == null) {
                    throw new RuntimeException("Nepostojeci prodavac");
                }

                OrderItemPK pk = new OrderItemPK(order.getId(), itemId);

                OrderItem oi = new OrderItem();
                oi.setOrderItemPK(pk);
                oi.setOrders(order);
                oi.setSellerUserId(seller);
                oi.setQuantity(qty);
                oi.setUnitPriceAtPurchase(unitPrice);

                em.persist(oi);
            }

            Transactions tr = new Transactions();
            tr.setOrderId(order);
            tr.setAmount(total);
            tr.setCreatedAt(new Date());

            em.persist(tr);

            em.getTransaction().commit();

            Response clearRsp = ps2ClearCart(context, producer, buyerId);
            if (clearRsp.getStatus() != 200) {
                return Response.status(Response.Status.OK)
                        .entity("Placeno. OrderID=" + order.getId() + " (Upozorenje: korpa nije obrisana)")
                        .build();
            }

            return Response.status(Response.Status.OK).entity("Placeno. OrderID=" + order.getId()).build();

        } catch (Exception e) {
            em.getTransaction().rollback();
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Greska pri placanju").build();
        }
    }
    
    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        
        JMSContext context = connFactory.createContext();
        JMSConsumer consumer = context.createConsumer(topic, "id = 3");
        JMSProducer producer = context.createProducer();

        while (true) {                
            try {

                Message m = consumer.receive();
                if (!(m instanceof TextMessage)) continue;
                TextMessage txtMsg = (TextMessage)m;
                int fun = txtMsg.getIntProperty("req");
                String cid = txtMsg.getStringProperty("cid");
                if (cid == null) cid = "";
                Response rsp = null;
                String[] prms = null;
                ObjectMessage objMsg = context.createObjectMessage();
                if(txtMsg.getText()!=null)
                    prms = txtMsg.getText().split("\\|");

                switch(fun) {
                    case 14:
                        int buyer = Integer.parseInt(prms[0]);
                        rsp = pay(context, producer, buyer);
                        break;
                    case 21:
                        buyer = Integer.parseInt(prms[0]);
                        rsp = getAllOrdersFromBuyer(buyer);
                        break;
                    case 22:
                        rsp = getOrders();
                        break;
                    case 23:
                        rsp = getTransactions();
                        break;
                    case 3:
                        int id = Integer.parseInt(prms[0]);
                        String address = prms[1];
                        String cityName = prms[2];
                        rsp = createUser(id, address, cityName);
                        break;
                    case 5:
                        id = Integer.parseInt(prms[0]);
                        address = prms[1];
                        cityName = prms[2];
                        rsp = changeAddressAndCity(id, address, cityName);
                        break;
                }

                if (rsp != null) {

                    objMsg.setIntProperty("idss", 3);
                    objMsg.setIntProperty("id", 0);
                    objMsg.setStringProperty("cid", cid);
                    objMsg.setObject((String)rsp.getEntity());
                    objMsg.setIntProperty("status", rsp.getStatus());
                    producer.send(topic, objMsg);
                }
            } catch (JMSException ex) {
                Logger.getLogger(Main.class.getName()).log(Level.SEVERE, null, ex);
            }
        }                
    }

}

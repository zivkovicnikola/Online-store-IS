/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package subsystem1;

import entities.City;
import entities.Role;
import entities.Users;
import java.math.BigDecimal;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.jms.ConnectionFactory;
import javax.annotation.Resource;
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
    
    private static EntityManagerFactory emf = Persistence.createEntityManagerFactory("subsystem1PU");
    private static EntityManager em = emf.createEntityManager();
    
    
    public static Response checkUsersCredentials(String username, String password) {

        List<Users> users = em.createNamedQuery("Users.findByUsername", Users.class).setParameter("username", username).getResultList();

        if (users.isEmpty() || !users.get(0).getPassword().equals(password))
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni kredencijali").build();
        
        Users u = users.get(0);
        
        boolean isAdmin = false;
        String roleName = "USER";

        List<Role> roles = u.getRoleList();
        if (roles != null) {
            for (Role r : roles) {
                if (r != null && r.getName() != null) {
                    String rn = r.getName().trim().toUpperCase();
                    if ("ADMIN".equals(rn)) {
                        isAdmin = true;
                        roleName = "ADMIN";
                        break;
                    }
                    if ("SELLER".equals(rn)) roleName = "SELLER";
                    if ("BUYER".equals(rn)) roleName = "BUYER";
                }
            }
        }

        return Response.status(Response.Status.OK).entity("Uspesna prijava|" + u.getId() + "|" + roleName).build();
    }
    
    public static Response createCity(String name){
        
        List<City> cities = em.createNamedQuery("City.findByName", City.class).setParameter("name", name).getResultList();
        
        if (!cities.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Grad vec postoji").build();
        
        City city = new City();
        city.setName(name);
        
        em.getTransaction().begin();
        em.persist(city);
        em.getTransaction().commit();
        
        return Response.status(Response.Status.OK).entity("Uspesno kreiran grad").build();
        
    }
        
    public static Response createUser(String username, String password, String name, String surname, String address, String cityName) {
        
        List<City> cities = em.createNamedQuery("City.findByName", City.class).setParameter("name", cityName).getResultList();
        
        if (cities.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Grad ne postoji").build();
        
        City city = cities.get(0);
        
        List<Users> existing = em.createNamedQuery("Users.findByUsername", Users.class).setParameter("username", username).getResultList();

        if (!existing.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik vec postoji").build();
            
        Users user = new Users();
        user.setFirstName(name);
        user.setLastName(surname);
        user.setUsername(username);
        user.setPassword(password);
        user.setAddress(address);
        user.setCityId(city);
        user.setBalance(BigDecimal.ZERO);
        
        em.getTransaction().begin();
        em.persist(user);
        em.getTransaction().commit();
        
        return Response.status(Response.Status.OK).entity("Uspesno kreiran korisnik|" + user.getId()).build();
    }
    
    public static Response getUsers() {
        
        TypedQuery<Users> tq = em.createQuery("SELECT u FROM Users u", Users.class);
        List<Users> users = tq.getResultList();
        
        if (users.isEmpty())
            return Response.status(Response.Status.NO_CONTENT).entity("Nema korisnika").build();
        
        StringBuilder sb = new StringBuilder();
        sb.append("user_id | first_name | last_name | username | city | address | balance\n");
        
        for (Users u : users) {
            sb.append(u.getId());
            sb.append(" ");
            sb.append(u.getFirstName());
            sb.append(" ");
            sb.append(u.getLastName());
            sb.append(" ");
            sb.append(u.getUsername());
            sb.append(" ");
            sb.append(u.getCityId().getName());
            sb.append(" ");
            sb.append(u.getAddress());
            sb.append(" ");
            sb.append(u.getBalance());
            sb.append("\n");
        }
        
        return Response.status(Response.Status.OK).entity(sb.toString()).build();
    }
    
    public static Response getCities() {
        
        TypedQuery<City> tq = em.createQuery("SELECT c FROM City c", City.class);
        List<City> cities = tq.getResultList();
        
        if (cities.isEmpty())
            return Response.status(Response.Status.NO_CONTENT).entity("Nema gradova").build();
        
        StringBuilder sb = new StringBuilder();
        sb.append("city_id | name\n");
        
        for (City c : cities) {
            sb.append(c.getId());
            sb.append(" ");
            sb.append(c.getName());
            sb.append("\n");
        }
        
        return Response.status(Response.Status.OK).entity(sb.toString()).build();
    }
    
    public static Response addMoney(String username, BigDecimal amount) {

        if (amount.compareTo(BigDecimal.ZERO) <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravan iznos").build();

        List<Users> users = em.createNamedQuery("Users.findByUsername", Users.class).setParameter("username", username).getResultList();

        if (users.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();

        Users user = users.get(0);

        em.getTransaction().begin();
        user.setBalance(user.getBalance().add(amount));
        em.getTransaction().commit();

        return Response.status(Response.Status.OK).entity("Uspesno dodat novac").build();
    }
    
    public static Response changeAddressAndCity(String username, String address, String cityName) {

        if (username == null || address == null || cityName == null || username.isEmpty() || address.isEmpty() || cityName.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();
        
        List<Users> users = em.createNamedQuery("Users.findByUsername", Users.class).setParameter("username", username).getResultList();

        if (users.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();
        

        Users user = users.get(0);
        
        List<City> cities = em.createNamedQuery("City.findByName", City.class).setParameter("name", cityName).getResultList();
        
        if (cities.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Grad ne postoji").build();
        
        City city = cities.get(0);

        em.getTransaction().begin();
        user.setAddress(address);
        user.setCityId(city);
        em.getTransaction().commit();

        return Response.status(Response.Status.OK).entity("Uspesno promenjeni grad i adresa|" + user.getId()).build();
    }
    
    public static Response hasEnoughMoney(int userId, BigDecimal amount) {

        if (userId <= 0 || amount == null || amount.compareTo(BigDecimal.ZERO) <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();

        Users user = em.find(Users.class, userId);
        if (user == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();

        if (user.getBalance().compareTo(amount) < 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Nema dovoljno sredstava").build();

        return Response.status(Response.Status.OK).entity("OK").build();
    }

    public static Response withdrawMoney(int userId, BigDecimal amount) {

        if (userId <= 0 || amount == null || amount.compareTo(BigDecimal.ZERO) <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();

        Users user = em.find(Users.class, userId);
        if (user == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();

        em.getTransaction().begin();
        try {
            if (user.getBalance().compareTo(amount) < 0) {
                em.getTransaction().rollback();
                return Response.status(Response.Status.BAD_REQUEST).entity("Nema dovoljno sredstava").build();
            }

            user.setBalance(user.getBalance().subtract(amount));
            em.getTransaction().commit();

            return Response.status(Response.Status.OK).entity("Uspesno naplaceno").build();

        } catch (Exception e) {
            em.getTransaction().rollback();
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Greska pri naplati").build();
        }
    }
    
    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        
        JMSContext context = connFactory.createContext();
        JMSConsumer consumer = context.createConsumer(topic, "id = 1");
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
                    case 1:
                        String username = prms[0];
                        String password = prms[1];
                        rsp = checkUsersCredentials(username, password);
                        break;
                    case 2:
                        String cityName = prms[0];
                        rsp = createCity(cityName);
                        break;
                    case 3:
                        username = prms[0];
                        password = prms[1];
                        String name = prms[2];
                        String surname = prms[3];
                        String address = prms[4];
                        cityName = prms[5];
                        rsp = createUser(username, password, name, surname, address, cityName);
                        break;
                    case 4:
                        username = prms[0];
                        BigDecimal money = new BigDecimal(prms[1]);
                        rsp = addMoney(username, money);
                        break;
                    case 5:
                        username = prms[0];
                        address = prms[1];
                        cityName = prms[2];
                        rsp = changeAddressAndCity(username, address, cityName);
                        break;
                    case 15:
                        rsp = getCities();
                        break;
                    case 16:
                        rsp = getUsers();
                        break;
                    case 6: {
                        int userId = Integer.parseInt(prms[0]);
                        BigDecimal amount = new BigDecimal(prms[1]);
                        rsp = hasEnoughMoney(userId, amount);
                        break;
                    }
                    case 7: {
                        int userId = Integer.parseInt(prms[0]);
                        BigDecimal amount = new BigDecimal(prms[1]);
                        rsp = withdrawMoney(userId, amount);
                        break;
                    }
                }

                if (rsp != null) {

                    objMsg.setIntProperty("idss", 1);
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

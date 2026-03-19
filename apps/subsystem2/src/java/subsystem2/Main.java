/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package subsystem2;

import entities.Cart;
import entities.CartItem;
import entities.CartItemPK;
import entities.Category;
import entities.Item;
import entities.Ss2User;
import entities.Wishlist;
import entities.WishlistItem;
import entities.WishlistItemPK;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
    
    private static EntityManagerFactory emf = Persistence.createEntityManagerFactory("subsystem2PU");
    private static EntityManager em = emf.createEntityManager();
    
    public static Response createCategory(String name, String parentType) {
        
        if (name == null || name.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();
        
        List<Category> categories = em.createNamedQuery("Category.findByName", Category.class).setParameter("name", name).getResultList();
        
        if (!categories.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Kategorija vec postoji").build();
        
        Category category = new Category();
        category.setName(name);
        
        if (parentType != null && !parentType.isEmpty()) {
            
            if (name.equalsIgnoreCase(parentType))
                return Response.status(Response.Status.BAD_REQUEST).entity("Kategorija ne moze biti sama sebi nadkategorija").build();
            
            List<Category> parents = em.createNamedQuery("Category.findByName", Category.class).setParameter("name", parentType).getResultList();
        
            if (parents.isEmpty())
                return Response.status(Response.Status.BAD_REQUEST).entity("Nadkategorija ne postoji").build();

            Category parentCategory = parents.get(0);

            category.setParentId(parentCategory);
        }
        
        em.getTransaction().begin();
        em.persist(category);
        em.getTransaction().commit();
        
        return Response.status(Response.Status.OK).entity("Uspesno kreirana kategorija").build();   
    }
    
    public static Response createItem(String name, String description, BigDecimal price, int discount, String categoryName, int sellerName) {
        
        if (name == null || name.isEmpty() || categoryName == null || categoryName.isEmpty() || price == null || price.compareTo(BigDecimal.ZERO) <= 0 || discount < 0 || discount > 100)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();
        
        List<Item> items = em.createNamedQuery("Item.findByNameAndSeller", Item.class).setParameter("name", name).setParameter("sellerId", sellerName).getResultList();
        
        if (!items.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Prodavac vec ima artikal ovog imena").build();
        
        List<Category> categories = em.createNamedQuery("Category.findByName", Category.class).setParameter("name", categoryName).getResultList();
        
        if (categories.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Kategorija ne postoji").build();
        
        List<Ss2User> sellers = em.createNamedQuery("Ss2User.findById", Ss2User.class).setParameter("id", sellerName).getResultList();
        
        if (sellers.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Prodavac ne postoji").build();
        
        Item item = new Item();
        item.setName(name);
        item.setPrice(price);
        item.setDiscountPercent(discount);
        item.setCategoryId(categories.get(0));
        item.setSellerUserId(sellers.get(0));
        
        if (description != null && !description.isEmpty())
            item.setDescription(description);
        
        em.getTransaction().begin();
        em.persist(item);
        em.getTransaction().commit();
        
        return Response.status(Response.Status.OK).entity("Uspesno kreiran artikal").build();   
    }
    
    public static Response changePrice(int sellerId, int itemID, BigDecimal newPrice) {
        
        if (newPrice == null || newPrice.compareTo(BigDecimal.ZERO) <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();
        
        List<Item> items = em.createNamedQuery("Item.findById", Item.class).setParameter("id", itemID).getResultList();

        if (items.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Artikal ne postoji").build();

        Item item = items.get(0);
        
        if (item.getSellerUserId() == null || item.getSellerUserId().getId() != sellerId)
            return Response.status(Response.Status.FORBIDDEN).entity("Nije dozvoljeno: artikal nije od ovog prodavca").build();

        em.getTransaction().begin();
        item.setPrice(newPrice);
        em.getTransaction().commit();

        return Response.status(Response.Status.OK).entity("Uspesno promenjena cena").build();
    }
    
    public static Response putDiscount(int sellerId, int itemID, int discount) {
        
        if (discount < 0 || discount > 100)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();
        
        List<Item> items = em.createNamedQuery("Item.findById", Item.class).setParameter("id", itemID).getResultList();

        if (items.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Artikal ne postoji").build();

        Item item = items.get(0);

        if (item.getSellerUserId() == null || item.getSellerUserId().getId() != sellerId)
            return Response.status(Response.Status.FORBIDDEN).entity("Nije dozvoljeno: artikal nije od ovog prodavca").build();
        
        em.getTransaction().begin();
        item.setDiscountPercent(discount);
        em.getTransaction().commit();

        return Response.status(Response.Status.OK).entity("Uspesno postavljen popust").build();
    }
    
    public static Response getCategories() {
        
        TypedQuery<Category> tq = em.createQuery("SELECT c FROM Category c", Category.class);
        List<Category> categories = tq.getResultList();
        
        if (categories.isEmpty())
            return Response.status(Response.Status.NO_CONTENT).entity("Nema kategorija").build();
        
        StringBuilder sb = new StringBuilder();
        sb.append("category_id | name | parent_category\n");
        
        for (Category c : categories) {
            sb.append(c.getId());
            sb.append(" ");
            sb.append(c.getName());
            sb.append(" ");
            
            if (c.getParentId() != null)
                sb.append(c.getParentId().getName());
            else
                sb.append("NULL");
            
            sb.append("\n");
        }
        
        return Response.status(Response.Status.OK).entity(sb.toString()).build();
    }
    
    public static Response addToCart(int buyerId, int itemId, int quantity) {

        if (buyerId <= 0 || itemId <= 0 || quantity <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();

        Ss2User buyer = em.find(Ss2User.class, buyerId);
        if (buyer == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();

        Item item = em.find(Item.class, itemId);
        if (item == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Artikal ne postoji").build();

        em.getTransaction().begin();
        
        try{
            List<Cart> carts = em.createNamedQuery("Cart.findByUserId", Cart.class).setParameter("userId", buyer).getResultList();

            Cart cart;
            if (carts.isEmpty()) {
                cart = new Cart();
                cart.setUserId(buyer);
                cart.setTotalPrice(BigDecimal.ZERO);
                em.persist(cart);
                em.flush();
            } else {
                cart = carts.get(0);
            }

            CartItemPK pk = new CartItemPK(cart.getId(), item.getId());
            CartItem cartItem = em.find(CartItem.class, pk);

            if (cartItem == null) {
                cartItem = new CartItem();
                cartItem.setCartItemPK(pk);
                cartItem.setCart(cart);
                cartItem.setItem(item);
                cartItem.setQuantity(quantity);
                em.persist(cartItem);
            } else {
                cartItem.setQuantity(cartItem.getQuantity() + quantity);
            }

            BigDecimal total = BigDecimal.ZERO;

            List<CartItem> cartItems = em.createNamedQuery("CartItem.findByCartId", CartItem.class).setParameter("cartId", cart.getId()).getResultList();

            for (CartItem ci : cartItems) {
                Item it = ci.getItem();

                BigDecimal discountMultiplier = BigDecimal.valueOf(100 - it.getDiscountPercent()).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);

                BigDecimal unitPrice = it.getPrice().multiply(discountMultiplier);
                BigDecimal line = unitPrice.multiply(BigDecimal.valueOf(ci.getQuantity()));
                total = total.add(line);
            }

            cart.setTotalPrice(total);

            em.getTransaction().commit();

            return Response.status(Response.Status.OK).entity("Uspesno dodat artikal u korpu").build();
        
        } catch (Exception e) {
            em.getTransaction().rollback();
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Greska pri dodavanju u korpu").build();
        }
    }
    
    public static Response removeFromCart(int buyerId, int itemId, int quantity) {

        if (buyerId <= 0 || itemId <= 0 || quantity <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();

        Ss2User buyer = em.find(Ss2User.class, buyerId);
        
        if (buyer == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();

        List<Cart> carts = em.createNamedQuery("Cart.findByUserId", Cart.class).setParameter("userId", buyer).getResultList();

        if (carts.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Korpa ne postoji").build();

        Cart cart = carts.get(0);

        CartItemPK pk = new CartItemPK(cart.getId(), itemId);
        CartItem cartItem = em.find(CartItem.class, pk);

        if (cartItem == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Artikal nije u korpi").build();

        em.getTransaction().begin();
        try {

            if (quantity >= cartItem.getQuantity())
                em.remove(cartItem);
            else
                cartItem.setQuantity(cartItem.getQuantity() - quantity);

            BigDecimal total = BigDecimal.ZERO;

            List<CartItem> cartItems = em.createNamedQuery("CartItem.findByCartId", CartItem.class).setParameter("cartId", cart.getId()).getResultList();

            for (CartItem ci : cartItems) {
                Item it = ci.getItem();

                BigDecimal discountMultiplier = BigDecimal.valueOf(100 - it.getDiscountPercent()).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);

                BigDecimal unitPrice = it.getPrice().multiply(discountMultiplier);
                BigDecimal line = unitPrice.multiply(BigDecimal.valueOf(ci.getQuantity()));

                total = total.add(line);
            }

            cart.setTotalPrice(total);

            em.getTransaction().commit();

            return Response.status(Response.Status.OK).entity("Uspesno uklonjen artikal iz korpe").build();

        } catch (Exception e) {
            em.getTransaction().rollback();
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Greska pri uklanjanju iz korpe").build();
        }
    }
    
    public static Response addToWishlist(int userId, int itemId) {

        if (userId <= 0 || itemId <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();

        Ss2User user = em.find(Ss2User.class, userId);
        
        if (user == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();

        Item item = em.find(Item.class, itemId);
        
        if (item == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Artikal ne postoji").build();

        em.getTransaction().begin();
        try {

            List<Wishlist> wishlists = em.createNamedQuery("Wishlist.findByUserId", Wishlist.class).setParameter("userId", user).getResultList();

            Wishlist wishlist;
            if (wishlists.isEmpty()) {
                wishlist = new Wishlist();
                wishlist.setUserId(user);
                wishlist.setCreatedAt(new Date());
                em.persist(wishlist);
                em.flush();
            } else {
                wishlist = wishlists.get(0);
            }

            WishlistItemPK pk = new WishlistItemPK(wishlist.getId(), item.getId());
            WishlistItem existing = em.find(WishlistItem.class, pk);

            if (existing != null) {
                em.getTransaction().rollback();
                return Response.status(Response.Status.BAD_REQUEST).entity("Artikal je vec u listi zelja").build();
            }

            WishlistItem wi = new WishlistItem();
            wi.setWishlistItemPK(pk);
            wi.setWishlist(wishlist);
            wi.setItem(item);
            wi.setAddedAt(new Date());

            em.persist(wi);

            em.getTransaction().commit();

            return Response.status(Response.Status.OK).entity("Uspesno dodat artikal u listu zelja").build();

        } catch (Exception e) {
            em.getTransaction().rollback();
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Greska pri dodavanju u listu zelja").build();
        }
    }
    
    public static Response removeFromWishlist(int userId, int itemId) {

        if (userId <= 0 || itemId <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();

        Ss2User user = em.find(Ss2User.class, userId);
        
        if (user == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();

        List<Wishlist> wishlists = em.createNamedQuery("Wishlist.findByUserId", Wishlist.class).setParameter("userId", user).getResultList();

        if (wishlists.isEmpty())
            return Response.status(Response.Status.BAD_REQUEST).entity("Lista zelja ne postoji").build();

        Wishlist wishlist = wishlists.get(0);

        WishlistItemPK pk = new WishlistItemPK(wishlist.getId(), itemId);
        WishlistItem wishlistItem = em.find(WishlistItem.class, pk);

        if (wishlistItem == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Artikal nije u listi zelja").build();

        em.getTransaction().begin();
        try {
            em.remove(wishlistItem);
            em.getTransaction().commit();

            return Response.status(Response.Status.OK).entity("Uspesno uklonjen artikal iz liste zelja").build();

        } catch (Exception e) {
            em.getTransaction().rollback();
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Greska pri uklanjanju iz liste zelja").build();
        }
    }
    
    public static Response getAllItemsFromCart(int buyerId) {

        if (buyerId <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();

        Ss2User buyer = em.find(Ss2User.class, buyerId);
        
        if (buyer == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();
        
        List<Cart> carts = em.createNamedQuery("Cart.findByUserId", Cart.class).setParameter("userId", buyer).getResultList();

        if (carts.isEmpty()) 
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik nema korpu").build();
        
        Cart cart = carts.get(0);

        List<CartItem> cartItems = em.createNamedQuery("CartItem.findByCartId", CartItem.class).setParameter("cartId", cart.getId()).getResultList();

        if (cartItems.isEmpty())
            return Response.status(Response.Status.NO_CONTENT).entity("Korpa je prazna").build();

        StringBuilder sb = new StringBuilder();
        sb.append("item_id | name | quantity | unit_price | discount | total_line\n");

        for (CartItem ci : cartItems) {

            Item item = ci.getItem();

            BigDecimal discountMultiplier = BigDecimal.valueOf(100 - item.getDiscountPercent()).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);

            BigDecimal unitPrice = item.getPrice().multiply(discountMultiplier);
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(ci.getQuantity()));

            sb.append(item.getId());
            sb.append(" ");
            sb.append(item.getName());
            sb.append(" ");
            sb.append(ci.getQuantity());
            sb.append(" ");
            sb.append(unitPrice);
            sb.append(" ");
            sb.append(item.getDiscountPercent());
            sb.append("% ");
            sb.append(lineTotal);
            sb.append("\n");
        }

        sb.append("TOTAL: ").append(cart.getTotalPrice());

        return Response.status(Response.Status.OK).entity(sb.toString()).build();
    }
    
    public static Response getAllItemsFromWishlist(int buyerId) {

        if (buyerId <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();

        Ss2User buyer = em.find(Ss2User.class, buyerId);
        
        if (buyer == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();
        
        List<Wishlist> wishlists = em.createNamedQuery("Wishlist.findByUserId", Wishlist.class).setParameter("userId", buyer).getResultList();

        if (wishlists.isEmpty()) 
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik nema listu zelja").build();
        
        Wishlist wishlist = wishlists.get(0);

        List<WishlistItem> listItems = em.createNamedQuery("WishlistItem.findByWishlistId", WishlistItem.class).setParameter("wishlistId", wishlist.getId()).getResultList();

        if (listItems.isEmpty())
            return Response.status(Response.Status.NO_CONTENT).entity("Lista zelja je prazna").build();

        StringBuilder sb = new StringBuilder();
        sb.append("item_id | name | unit_price | discount\n");

        for (WishlistItem wi : listItems) {

            Item item = wi.getItem();

            BigDecimal discountMultiplier = BigDecimal.valueOf(100 - item.getDiscountPercent()).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);

            BigDecimal unitPrice = item.getPrice().multiply(discountMultiplier);

            sb.append(item.getId());
            sb.append(" ");
            sb.append(item.getName());
            sb.append(" ");
            sb.append(unitPrice);
            sb.append(" ");
            sb.append(item.getDiscountPercent());
            sb.append("%\n");
        }

        return Response.status(Response.Status.OK).entity(sb.toString()).build();
    }
    
    public static Response getAllItemsFromSeller(int sellerId) {

        if (sellerId <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();

        Ss2User seller = em.find(Ss2User.class, sellerId);
        
        if (seller == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();
        
        List<Item> items = em.createQuery("SELECT i FROM Item i WHERE i.sellerUserId = :seller", Item.class).setParameter("seller", seller).getResultList();

        if (items.isEmpty()) 
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik nema artikle na prodaju").build();

        StringBuilder sb = new StringBuilder();
        sb.append("item_id | name | unit_price | discount\n");

        for (Item i : items) {

            BigDecimal discountMultiplier = BigDecimal.valueOf(100 - i.getDiscountPercent()).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);

            BigDecimal unitPrice = i.getPrice().multiply(discountMultiplier);

            sb.append(i.getId());
            sb.append(" ");
            sb.append(i.getName());
            sb.append(" ");
            sb.append(unitPrice);
            sb.append(" ");
            sb.append(i.getDiscountPercent());
            sb.append("%\n");
        }

        return Response.status(Response.Status.OK).entity(sb.toString()).build();
    }
    
    public static Response getCartForPayment(int buyerId) {

        if (buyerId <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();

        Ss2User buyer = em.find(Ss2User.class, buyerId);

        if (buyer == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();

        List<Cart> carts = em.createNamedQuery("Cart.findByUserId", Cart.class).setParameter("userId", buyer).getResultList();

        if (carts.isEmpty())
            return Response.status(Response.Status.NO_CONTENT).entity("Korisnik nema korpu").build();

        Cart cart = carts.get(0);

        List<CartItem> cartItems = em.createNamedQuery("CartItem.findByCartId", CartItem.class).setParameter("cartId", cart.getId()).getResultList();

        if (cartItems.isEmpty())
            return Response.status(Response.Status.NO_CONTENT).entity("Korpa je prazna").build();

        StringBuilder itemsSb = new StringBuilder();

        for (CartItem ci : cartItems) {
            Item it = ci.getItem();

            int itemId = it.getId();
            int sellerId = it.getSellerUserId().getId();
            int qty = ci.getQuantity();

            BigDecimal discountMultiplier = BigDecimal.valueOf(100 - it.getDiscountPercent()).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);

            BigDecimal unitPrice = it.getPrice().multiply(discountMultiplier);

            itemsSb.append(itemId).append(",")
                   .append(sellerId).append(",")
                   .append(qty).append(",")
                   .append(unitPrice.toPlainString())
                   .append(";");
        }

        if (itemsSb.length() > 0) itemsSb.setLength(itemsSb.length() - 1);

        String payload = "TOTAL=" + cart.getTotalPrice().toPlainString() + "|" + itemsSb.toString();

        return Response.status(Response.Status.OK).entity(payload).build();
    }

    public static Response clearCart(int buyerId) {

        if (buyerId <= 0)
            return Response.status(Response.Status.BAD_REQUEST).entity("Neispravni parametri").build();

        Ss2User buyer = em.find(Ss2User.class, buyerId);

        if (buyer == null)
            return Response.status(Response.Status.BAD_REQUEST).entity("Korisnik ne postoji").build();

        List<Cart> carts = em.createNamedQuery("Cart.findByUserId", Cart.class).setParameter("userId", buyer).getResultList();

        if (carts.isEmpty())
            return Response.status(Response.Status.NO_CONTENT).entity("Korisnik nema korpu").build();

        Cart cart = carts.get(0);

        em.getTransaction().begin();
        try {
            List<CartItem> cartItems = em.createNamedQuery("CartItem.findByCartId", CartItem.class).setParameter("cartId", cart.getId()).getResultList();

            for (CartItem ci : cartItems) {
                em.remove(ci);
            }

            cart.setTotalPrice(BigDecimal.ZERO);

            em.getTransaction().commit();
            return Response.status(Response.Status.OK).entity("Korpa ociscena").build();

        } catch (Exception e) {
            em.getTransaction().rollback();
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Greska pri brisanju korpe").build();
        }
    }
    
    public static Response createUser(int id) {

        Ss2User user = new Ss2User();
        user.setId(id);

        Cart cart = new Cart();
        cart.setUserId(user);
        cart.setTotalPrice(BigDecimal.ZERO);

        Wishlist wishlist = new Wishlist();
        wishlist.setUserId(user);
        wishlist.setCreatedAt(new Date());

        em.getTransaction().begin();
        em.persist(user);
        em.persist(cart);
        em.persist(wishlist);
        em.getTransaction().commit();

        return Response.status(Response.Status.OK).entity("Uspesno kreiran korisnik").build();
    }
    
    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        
        JMSContext context = connFactory.createContext();
        JMSConsumer consumer = context.createConsumer(topic, "id = 2");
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
                    case 6:
                        String categoryName = prms[0];
                        if (prms.length == 1)
                            rsp = createCategory(categoryName, null);
                        else {
                            String parentType = prms[1];
                            rsp = createCategory(categoryName, parentType);
                        }
                        break;
                    case 7:
                        String name = prms[0];
                        String desc = "";
                        int i = 0;
                        if (prms.length == 6) {
                            desc = prms[1];
                            i = 1;
                        }
                        BigDecimal price = new BigDecimal(prms[1+i]);
                        int discount = Integer.parseInt(prms[2+i]);
                        categoryName = prms[3+i];
                        int seller = Integer.parseInt(prms[4+i]);
                        rsp = createItem(name, desc, price, discount, categoryName, seller);
                        break;
                    case 8:
                        int sellerId = Integer.parseInt(prms[0]);
                        int itemId = Integer.parseInt(prms[1]);
                        BigDecimal newPrice = new BigDecimal(prms[2]);
                        rsp = changePrice(sellerId, itemId, newPrice);
                        break;
                    case 9:
                        sellerId = Integer.parseInt(prms[0]);
                        itemId = Integer.parseInt(prms[1]);
                        discount = Integer.parseInt(prms[2]);
                        rsp = putDiscount(sellerId, itemId, discount);
                        break;
                    case 10:
                        int buyerId = Integer.parseInt(prms[0]);
                        itemId = Integer.parseInt(prms[1]);
                        int quantity = Integer.parseInt(prms[2]);
                        rsp = addToCart(buyerId, itemId, quantity);
                        break;
                    case 11:
                        buyerId = Integer.parseInt(prms[0]);
                        itemId = Integer.parseInt(prms[1]);
                        quantity = Integer.parseInt(prms[2]);
                        rsp = removeFromCart(buyerId, itemId, quantity);
                        break;
                    case 12:
                        buyerId = Integer.parseInt(prms[0]);
                        itemId = Integer.parseInt(prms[1]);
                        rsp = addToWishlist(buyerId, itemId);
                        break;
                    case 13:
                        buyerId = Integer.parseInt(prms[0]);
                        itemId = Integer.parseInt(prms[1]);
                        rsp = removeFromWishlist(buyerId, itemId);
                        break;
                    case 17:
                        rsp = getCategories();
                        break;
                    case 18:
                        seller = Integer.parseInt(prms[0]);
                        rsp = getAllItemsFromSeller(seller);
                        break;
                    case 19:
                        buyerId = Integer.parseInt(prms[0]);
                        rsp = getAllItemsFromCart(buyerId);
                        break;
                    case 20:
                        buyerId = Integer.parseInt(prms[0]);
                        rsp = getAllItemsFromWishlist(buyerId);
                        break;
                    case 24:
                        buyerId = Integer.parseInt(prms[0]);
                        rsp = getCartForPayment(buyerId);
                        break;
                    case 25:
                        buyerId = Integer.parseInt(prms[0]);
                        rsp = clearCart(buyerId);
                        break;
                    case 3:
                        int id = Integer.parseInt(prms[0]);
                        rsp = createUser(id);
                        break;
                }

                if (rsp != null) {

                    objMsg.setIntProperty("idss", 2);
                    objMsg.setIntProperty("id", 0);
                    objMsg.setStringProperty("cid", cid);
                    objMsg.setObject((String)rsp.getEntity());
                    objMsg.setIntProperty("status", rsp.getStatus());
                    producer.send(topic, objMsg);
                }
            } catch (JMSException ex) {
                Logger.getLogger(Main.class.getName()).log(Level.SEVERE, null, ex);
            } catch (Exception e) {
                Logger.getLogger(Main.class.getName()).log(Level.SEVERE, null, e);
            }
        }                
    }
    
}

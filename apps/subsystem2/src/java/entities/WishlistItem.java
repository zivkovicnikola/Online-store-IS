/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package entities;

import java.io.Serializable;
import java.util.Date;
import javax.persistence.Basic;
import javax.persistence.Column;
import javax.persistence.EmbeddedId;
import javax.persistence.Entity;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.NamedQueries;
import javax.persistence.NamedQuery;
import javax.persistence.Table;
import javax.persistence.Temporal;
import javax.persistence.TemporalType;
import javax.validation.constraints.NotNull;
import javax.xml.bind.annotation.XmlRootElement;

/**
 *
 * @author Znikola
 */
@Entity
@Table(name = "wishlist_item")
@XmlRootElement
@NamedQueries({
    @NamedQuery(name = "WishlistItem.findAll", query = "SELECT w FROM WishlistItem w"),
    @NamedQuery(name = "WishlistItem.findByWishlistId", query = "SELECT w FROM WishlistItem w WHERE w.wishlistItemPK.wishlistId = :wishlistId"),
    @NamedQuery(name = "WishlistItem.findByItemId", query = "SELECT w FROM WishlistItem w WHERE w.wishlistItemPK.itemId = :itemId"),
    @NamedQuery(name = "WishlistItem.findByAddedAt", query = "SELECT w FROM WishlistItem w WHERE w.addedAt = :addedAt")})
public class WishlistItem implements Serializable {

    private static final long serialVersionUID = 1L;
    @EmbeddedId
    protected WishlistItemPK wishlistItemPK;
    @Basic(optional = false)
    @NotNull
    @Column(name = "added_at")
    @Temporal(TemporalType.TIMESTAMP)
    private Date addedAt;
    @JoinColumn(name = "item_id", referencedColumnName = "id", insertable = false, updatable = false)
    @ManyToOne(optional = false)
    private Item item;
    @JoinColumn(name = "wishlist_id", referencedColumnName = "id", insertable = false, updatable = false)
    @ManyToOne(optional = false)
    private Wishlist wishlist;

    public WishlistItem() {
    }

    public WishlistItem(WishlistItemPK wishlistItemPK) {
        this.wishlistItemPK = wishlistItemPK;
    }

    public WishlistItem(WishlistItemPK wishlistItemPK, Date addedAt) {
        this.wishlistItemPK = wishlistItemPK;
        this.addedAt = addedAt;
    }

    public WishlistItem(int wishlistId, int itemId) {
        this.wishlistItemPK = new WishlistItemPK(wishlistId, itemId);
    }

    public WishlistItemPK getWishlistItemPK() {
        return wishlistItemPK;
    }

    public void setWishlistItemPK(WishlistItemPK wishlistItemPK) {
        this.wishlistItemPK = wishlistItemPK;
    }

    public Date getAddedAt() {
        return addedAt;
    }

    public void setAddedAt(Date addedAt) {
        this.addedAt = addedAt;
    }

    public Item getItem() {
        return item;
    }

    public void setItem(Item item) {
        this.item = item;
    }

    public Wishlist getWishlist() {
        return wishlist;
    }

    public void setWishlist(Wishlist wishlist) {
        this.wishlist = wishlist;
    }

    @Override
    public int hashCode() {
        int hash = 0;
        hash += (wishlistItemPK != null ? wishlistItemPK.hashCode() : 0);
        return hash;
    }

    @Override
    public boolean equals(Object object) {
        // TODO: Warning - this method won't work in the case the id fields are not set
        if (!(object instanceof WishlistItem)) {
            return false;
        }
        WishlistItem other = (WishlistItem) object;
        if ((this.wishlistItemPK == null && other.wishlistItemPK != null) || (this.wishlistItemPK != null && !this.wishlistItemPK.equals(other.wishlistItemPK))) {
            return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return "entities.WishlistItem[ wishlistItemPK=" + wishlistItemPK + " ]";
    }
    
}

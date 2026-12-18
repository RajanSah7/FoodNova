package com.foodnova.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "menu_item")
public class MenuItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "canteen_id")
    private Canteen canteen;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "station_id")
    private Station station;
    private String code;
    private String name;
    @Column(name = "name_ta") private String nameTa;
    private String icon;
    private BigDecimal price;
    @Column(name = "prep_time_min") private int prepTimeMin;
    @Column(name = "batch_size") private int batchSize;
    private boolean veg;
    private boolean available;
    @Column(name = "stock_start") private int stockStart;
    @Column(name = "stock_left") private int stockLeft;
    @Column(name = "stock_date") private LocalDate stockDate;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Canteen getCanteen() { return canteen; }
    public void setCanteen(Canteen canteen) { this.canteen = canteen; }
    public Station getStation() { return station; }
    public void setStation(Station station) { this.station = station; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNameTa() { return nameTa; }
    public void setNameTa(String nameTa) { this.nameTa = nameTa; }
    public String getIcon() { return icon; }
    public void setIcon(String icon) { this.icon = icon; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public int getPrepTimeMin() { return prepTimeMin; }
    public void setPrepTimeMin(int prepTimeMin) { this.prepTimeMin = prepTimeMin; }
    public int getBatchSize() { return batchSize; }
    public void setBatchSize(int batchSize) { this.batchSize = batchSize; }
    public boolean isVeg() { return veg; }
    public void setVeg(boolean veg) { this.veg = veg; }
    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }
    public int getStockStart() { return stockStart; }
    public void setStockStart(int stockStart) { this.stockStart = stockStart; }
    public int getStockLeft() { return stockLeft; }
    public void setStockLeft(int stockLeft) { this.stockLeft = stockLeft; }
    public LocalDate getStockDate() { return stockDate; }
    public void setStockDate(LocalDate stockDate) { this.stockDate = stockDate; }
}

package com.foodnova.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "station")
public class Station {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "canteen_id")
    private Canteen canteen;
    private String code;
    private String name;
    @Column(name = "name_ta") private String nameTa;
    /** Parallel units of this station, e.g. 2 fryers. Each unit cooks one batch at a time. */
    private int units;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Canteen getCanteen() { return canteen; }
    public void setCanteen(Canteen canteen) { this.canteen = canteen; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNameTa() { return nameTa; }
    public void setNameTa(String nameTa) { this.nameTa = nameTa; }
    public int getUnits() { return units; }
    public void setUnits(int units) { this.units = units; }
}

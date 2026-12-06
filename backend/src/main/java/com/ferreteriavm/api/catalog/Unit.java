package com.ferreteriavm.api.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "units")
public class Unit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String name;

    @Column(nullable = false, length = 16)
    private String abbreviation;

    @Column(name = "allows_fraction", nullable = false)
    private boolean allowsFraction;

    protected Unit() {}

    public Unit(String name, String abbreviation, boolean allowsFraction) {
        this.name = name;
        this.abbreviation = abbreviation;
        this.allowsFraction = allowsFraction;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getAbbreviation() {
        return abbreviation;
    }

    public boolean isAllowsFraction() {
        return allowsFraction;
    }

    public void update(String name, String abbreviation, boolean allowsFraction) {
        this.name = name;
        this.abbreviation = abbreviation;
        this.allowsFraction = allowsFraction;
    }
}

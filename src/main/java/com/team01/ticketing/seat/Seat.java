package com.team01.ticketing.seat;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

@Entity
@Table(name = "seat")
public class Seat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "schedule_id", nullable = false)
    private Long scheduleId;

    @Column(name = "seat_name", nullable = false, length = 20)
    private String seatName;

    @Column(nullable = false, length = 20)
    private String grade;

    @Column(nullable = false)
    private int price;

    @Transient
    private boolean available;

    protected Seat() {
    }

    public Seat(Long scheduleId, String seatName, String grade, int price) {
        this.scheduleId = scheduleId;
        this.seatName = seatName;
        this.grade = grade;
        this.price = price;
    }

    public Long getId() {
        return id;
    }

    @JsonIgnore
    public Long getScheduleId() {
        return scheduleId;
    }

    public String getSeatName() {
        return seatName;
    }

    public String getGrade() {
        return grade;
    }

    public int getPrice() {
        return price;
    }

    public boolean isAvailable() {
        return available;
    }

    void setAvailable(boolean available) {
        this.available = available;
    }
}

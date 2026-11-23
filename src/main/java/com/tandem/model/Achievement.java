package com.tandem.model;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="achievements") public class Achievement{
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;@Column(nullable=false,unique=true,length=60) private String code;@Column(nullable=false,length=120) private String title;@Column(nullable=false,length=500) private String description;@Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
 protected Achievement(){}public Achievement(String code,String title,String description){this.code=code;this.title=title;this.description=description;}public Long getId(){return id;}public String getCode(){return code;}public String getTitle(){return title;}public String getDescription(){return description;}
}

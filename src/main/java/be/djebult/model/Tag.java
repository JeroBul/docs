package be.djebult.model;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "tag", uniqueConstraints = @UniqueConstraint(columnNames = "name"))
public class Tag extends PanacheEntity {
    @Column(nullable = false)
    public String name;

    public static Tag findByName(String name) {
        return find("name", name).firstResult();
    }
}

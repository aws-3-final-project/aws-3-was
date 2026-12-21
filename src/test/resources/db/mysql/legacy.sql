CREATE TABLE hospitals (id INT PRIMARY KEY);
CREATE TABLE appointments (id INT PRIMARY KEY, hospital_id INT NOT NULL,
    CONSTRAINT FKeeih4i61q7xq9esuqp1xi6flp FOREIGN KEY (hospital_id) REFERENCES hospitals(id));
CREATE TABLE pets (id INT PRIMARY KEY);
CREATE TABLE visits (id INT PRIMARY KEY, pet_id INT,
    FOREIGN KEY (pet_id) REFERENCES pets(id));

fn main() {
    let mission_name = "Apollo";
    let countdown = vec![5, 4, 3, 2, 1];
    println!("Initializing launch sequence for: {}", mission_name);
    
    for number in countdown {
        if number == 3 {
            println!("{}... Main engine start!", number);
        } else {
            println!("{}...", number);
        }
    }
    
    let status = "Liftoff!";
    if status == "Liftoff!" {
        println!("{} Mission {} is in the air!", status, mission_name);
    } else {
        println!("Launch aborted.");
    }
}

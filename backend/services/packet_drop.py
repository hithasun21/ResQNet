import random

from services.simulation_graph import generate_simulation


def simulate_packet_drop(message):

    simulation = generate_simulation(message)

    return simulation